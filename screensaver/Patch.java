import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.DexFile;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableDexFile;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

public final class Patch {
    private static final String TARGET = "Lcom/android/server/display/DisplayPowerController;";
    private static final String BRIDGE = "Lcom/android/server/display/B6LogoRouting;";
    private static final String RESOLVER = "Landroid/content/ContentResolver;";
    private static final String BUNDLE = "Landroid/os/Bundle;";
    private static final List<String> ARGUMENTS = List.of(
            "Landroid/net/Uri;", "Ljava/lang/String;", "Ljava/lang/String;", BUNDLE);
    private static final List<String> BRIDGE_ARGUMENTS = List.of(
            RESOLVER, "Landroid/net/Uri;", "Ljava/lang/String;", "Ljava/lang/String;", BUNDLE,
            "Ljava/lang/Object;");
    private static final Set<String> CALLBACKS = Set.of("showBackLogo", "hideBackLogo");

    public static void main(String[] args) throws Exception {
        DexFile original = DexFileFactory.loadDexFile(new File(args[0]), null);
        DexFile helper = DexFileFactory.loadDexFile(new File(args[1]), null);
        List<ClassDef> classes = new ArrayList<>();
        Set<String> changed = new TreeSet<>();
        Set<String> originalTypes = new TreeSet<>();
        for (ClassDef def : original.getClasses()) {
            originalTypes.add(def.getType());
            if (TARGET.equals(def.getType())) {
                classes.add(patchClass(def, changed));
            } else {
                classes.add(def);
            }
        }
        if (!changed.equals(CALLBACKS) || originalTypes.contains(BRIDGE) || helper.getClasses().size() != 1) {
            throw new IllegalStateException("Unexpected patch scope");
        }
        ClassDef bridge = helper.getClasses().iterator().next();
        if (!BRIDGE.equals(bridge.getType())) {
            throw new IllegalStateException("Wrong helper class");
        }
        classes.add(bridge);
        DexPool.writeTo(args[2], new ImmutableDexFile(original.getOpcodes(), classes));
        DexFile patched = DexFileFactory.loadDexFile(new File(args[2]), null);
        originalTypes.add(BRIDGE);
        Set<String> patchedTypes = new TreeSet<>();
        Set<String> verified = new TreeSet<>();
        for (ClassDef c : patched.getClasses()) {
            patchedTypes.add(c.getType());
            for (Method m : c.getMethods()) {
                if (m.getImplementation() == null) {
                    continue;
                }
                for (Instruction ins : m.getImplementation().getInstructions()) {
                    if (ins instanceof ReferenceInstruction && matches(((ReferenceInstruction) ins).getReference(), BRIDGE, BRIDGE_ARGUMENTS)) {
                        if (ins.getOpcode() != Opcode.INVOKE_STATIC_RANGE || !TARGET.equals(c.getType())
                                || !CALLBACKS.contains(m.getName()) || !verified.add(m.getName())) {
                            throw new IllegalStateException("Unexpected bridge call");
                        }
                    }
                }
            }
        }
        if (!originalTypes.equals(patchedTypes) || !verified.equals(CALLBACKS)) {
            throw new IllegalStateException("Re-read verification failed");
        }
        System.out.println("PASS: only the two intended call sites reference the helper");
    }

    private static ClassDef patchClass(ClassDef def, Set<String> changed) {
        List<Method> methods = new ArrayList<>();
        for (Method method : def.getMethods()) {
            if (!CALLBACKS.contains(method.getName()) || !method.getParameterTypes().isEmpty()) {
                methods.add(method);
                continue;
            }
            MutableMethodImplementation body = new MutableMethodImplementation(method.getImplementation());
            int replacements = 0;
            for (int i = 0; i < body.getInstructions().size(); i++) {
                Instruction candidate = body.getInstructions().get(i);
                if (!(candidate instanceof Instruction35c) || candidate.getOpcode() != Opcode.INVOKE_VIRTUAL) {
                    continue;
                }
                Instruction35c invoke = (Instruction35c) candidate;
                if (!matches(invoke.getReference(), RESOLVER, ARGUMENTS)) {
                    continue;
                }
                if (body.getRegisterCount() != 6 || (method.getAccessFlags() & 8) != 0
                        || invoke.getRegisterCount() != 5 || invoke.getRegisterC() != 0 || invoke.getRegisterD() != 1
                        || invoke.getRegisterE() != 2 || invoke.getRegisterF() != 3 || invoke.getRegisterG() != 4) {
                    throw new IllegalStateException("Unexpected resolver registers in " + method.getName());
                }
                body.replaceInstruction(i, new BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, 0, 6,
                        new ImmutableMethodReference(BRIDGE, "call", BRIDGE_ARGUMENTS, BUNDLE)));
                replacements++;
            }
            if (replacements != 1 || !changed.add(method.getName())) {
                throw new IllegalStateException("Unexpected number of call sites in " + method.getName());
            }
            methods.add(new ImmutableMethod(method.getDefiningClass(), method.getName(), method.getParameters(),
                    method.getReturnType(), method.getAccessFlags(), method.getAnnotations(),
                    method.getHiddenApiRestrictions(), body));
        }
        return new ImmutableClassDef(def.getType(), def.getAccessFlags(), def.getSuperclass(), def.getInterfaces(),
                def.getSourceFile(), def.getAnnotations(), def.getFields(), methods);
    }

    private static boolean matches(Object value, String owner, List<String> parameters) {
        if (!(value instanceof MethodReference)) {
            return false;
        }
        MethodReference ref = (MethodReference) value;
        return owner.equals(ref.getDefiningClass()) && "call".equals(ref.getName())
                && parameters.equals(ref.getParameterTypes()) && BUNDLE.equals(ref.getReturnType());
    }
}
