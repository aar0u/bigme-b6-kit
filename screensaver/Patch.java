import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.DexFile;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction11n;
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
import java.util.function.UnaryOperator;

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
        if (args.length == 3 && "owner-frontlight".equals(args[1])) {
            patchOwnerFrontlight(original, args[2]);
            return;
        }
        DexFile helper = DexFileFactory.loadDexFile(new File(args[1]), null);
        List<ClassDef> classes = new ArrayList<>();
        Set<String> changed = new TreeSet<>();
        Set<String> originalTypes = new TreeSet<>();
        for (ClassDef def : original.getClasses()) {
            originalTypes.add(def.getType());
            if (TARGET.equals(def.getType())) {
                classes.add(rewriteMethods(def, method -> patchLogoCallback(method, changed)));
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

    private static void patchOwnerFrontlight(DexFile original, String output) throws Exception {
        List<ClassDef> classes = new ArrayList<>();
        Method openLight = findOpenLight(original);
        MutableMethodImplementation body = new MutableMethodImplementation(openLight.getImplementation());
        body.replaceInstruction(frontlightUserIndex(body, -2), new BuilderInstruction11n(Opcode.CONST_4, 5, 0));
        for (ClassDef def : original.getClasses()) {
            classes.add(TARGET.equals(def.getType())
                    ? rewriteMethods(def, method -> openLight.equals(method) ? withBody(method, body) : method)
                    : def);
        }
        DexPool.writeTo(output, new ImmutableDexFile(original.getOpcodes(), classes));
        DexFile patched = DexFileFactory.loadDexFile(new File(output), null);
        frontlightUserIndex(new MutableMethodImplementation(findOpenLight(patched).getImplementation()), 0);
        System.out.println("PASS: both frontlight reads use the owner in openLight");
    }

    private static Method findOpenLight(DexFile dex) {
        ClassDef controller = dex.getClasses().stream().filter(c -> TARGET.equals(c.getType()))
                .findFirst().orElseThrow();
        for (Method method : controller.getMethods()) {
            if ("openLight".equals(method.getName()) && method.getParameterTypes().isEmpty()
                    && "V".equals(method.getReturnType())) {
                return method;
            }
        }
        throw new IllegalStateException("Missing openLight()V");
    }

    private static int frontlightUserIndex(MutableMethodImplementation body, int user) {
        if (body.getRegisterCount() != 7) {
            throw new IllegalStateException("Unexpected openLight register count");
        }
        int index = -1;
        int reads = 0;
        for (int i = 0; i < body.getInstructions().size(); i++) {
            Instruction ins = body.getInstructions().get(i);
            if (ins instanceof Instruction11n && ins.getOpcode() == Opcode.CONST_4
                    && ((Instruction11n) ins).getRegisterA() == 5) {
                if (index != -1 || ((Instruction11n) ins).getNarrowLiteral() != user) {
                    throw new IllegalStateException("Unexpected frontlight settings user");
                }
                index = i;
            }
            if (ins instanceof Instruction35c && ins.getOpcode() == Opcode.INVOKE_STATIC) {
                Instruction35c call = (Instruction35c) ins;
                if (call.getReference() instanceof MethodReference) {
                    MethodReference ref = (MethodReference) call.getReference();
                    if ("Landroid/provider/Settings$System;".equals(ref.getDefiningClass())
                            && "getIntForUser".equals(ref.getName())) {
                        if (index == -1 || call.getRegisterCount() != 4 || call.getRegisterF() != 5) {
                            throw new IllegalStateException("Unexpected frontlight settings read");
                        }
                        reads++;
                    }
                }
            }
        }
        if (reads != 2) throw new IllegalStateException("Expected two frontlight settings reads");
        return index;
    }

    private static Method patchLogoCallback(Method method, Set<String> changed) {
        if (!CALLBACKS.contains(method.getName()) || !method.getParameterTypes().isEmpty()) {
            return method;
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
        return withBody(method, body);
    }

    private static ClassDef rewriteMethods(ClassDef def, UnaryOperator<Method> rewrite) {
        List<Method> methods = new ArrayList<>();
        for (Method method : def.getMethods()) {
            methods.add(rewrite.apply(method));
        }
        return new ImmutableClassDef(def.getType(), def.getAccessFlags(), def.getSuperclass(), def.getInterfaces(),
                def.getSourceFile(), def.getAnnotations(), def.getFields(), methods);
    }

    private static Method withBody(Method method, MutableMethodImplementation body) {
        return new ImmutableMethod(method.getDefiningClass(), method.getName(), method.getParameters(),
                method.getReturnType(), method.getAccessFlags(), method.getAnnotations(),
                method.getHiddenApiRestrictions(), body);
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
