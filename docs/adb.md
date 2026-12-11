# Persistent ADB

Android wireless debugging and traditional ADB TCP mode are different.

- Wireless debugging uses pairing, TLS, and dynamic ports.
- `adb tcpip 5555` enables traditional network ADB for the current boot.
- `persist.adb.tcp.port=5555` preserved the port across reboots on the tested rooted firmware.

## Enable

Start from an already authorized ADB connection:

```sh
adb -s "$ADB_SERIAL" shell 'su -c "setprop persist.adb.tcp.port 5555"'
adb -s "$ADB_SERIAL" shell getprop persist.adb.tcp.port
adb -s "$ADB_SERIAL" tcpip 5555
```

The property read must return `5555`, with no error from the preceding write.

Connect to the device's current IP:

```sh
adb connect DEVICE_IP:5555
```

Reboot and reconnect to verify persistence. Set a DHCP reservation on the router if a stable IP is needed; a fixed port does not fix the IP.

On the tested firmware, this does not require the paired wireless-debugging switch to remain enabled. Keep USB debugging enabled and verify connectivity after changing either switch.

## Security

Traditional TCP ADB does not use wireless debugging's TLS transport. Use it only on a trusted LAN. Do not expose it through router port forwarding.

Keep authorized computers under adult control. An authorized computer with approved Magisk shell access can change child restrictions.

## Disable

Connect by USB first. These commands can disconnect network ADB:

```sh
adb -s "$USB_SERIAL" shell 'su -c "setprop persist.adb.tcp.port -1"'
adb -s "$USB_SERIAL" usb
```

Reboot and confirm that port 5555 no longer accepts a connection.
