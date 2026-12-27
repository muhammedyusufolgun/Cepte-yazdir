package com.olgun.cepteyazdir;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;
import java.util.UUID;

/**
 * Discovers actual USB host devices and verifies access to standard printer interfaces.
 * Does not change the system's USB role, claim printer interfaces or send print data.
 */
final class UsbPrinterConnection {
    private final Activity activity;
    private final TextView statusView;
    private final UsbManager manager;
    private final boolean supportsHost;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final String permissionAction;
    private PendingIntent permissionIntent;
    private boolean receiverRegistered;
    private boolean running;
    private boolean destroyed;
    private AlertDialog dialog;
    private AlertDialog chooser;
    private String pendingDeviceName;
    private String verifiedDeviceName;
    private String resultMessage = "";
    private String lastDialogText = "";

    private static final class Scan {
        final ArrayList<UsbDevice> devices = new ArrayList<>();
        final ArrayList<UsbDevice> printers = new ArrayList<>();
        boolean usbPower;
        boolean readFailed;
    }

    private final BroadcastReceiver permissionReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (destroyed || !permissionAction.equals(intent.getAction()) || pendingDeviceName == null) return;
            String name = pendingDeviceName;
            pendingDeviceName = null;
            // Re-check the live device and the actual OS permission; never trust broadcast extras.
            UsbDevice device = findPrinter(scan(),name);
            try {
                if (device == null) {
                    resultMessage = "Yazıcı bağlantısı kesildi.";
                } else if (manager.hasPermission(device)) {
                    verifyAccess(device);
                } else {
                    resultMessage = "USB erişim izni verilmedi.";
                }
            } catch (RuntimeException e) {
                resultMessage = "USB erişimi doğrulanamadı.";
            }
            refresh();
        }
    };

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (!running || destroyed) return;
            refresh();
            handler.postDelayed(this, 1500);
        }
    };

    UsbPrinterConnection(Activity activity, TextView statusView) {
        this.activity = activity;
        this.statusView = statusView;
        manager = (UsbManager) activity.getSystemService(Context.USB_SERVICE);
        supportsHost = activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_USB_HOST);
        permissionAction = activity.getPackageName() + ".USB_PERMISSION." + UUID.randomUUID();
        statusView.setOnClickListener(v -> showDialog());
        statusView.setFocusable(true);
        try {
            IntentFilter filter = new IntentFilter(permissionAction);
            if (Build.VERSION.SDK_INT >= 33) {
                activity.registerReceiver(permissionReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                activity.registerReceiver(permissionReceiver, filter);
            }
            receiverRegistered = true;
            Intent response = new Intent(permissionAction).setPackage(activity.getPackageName());
            permissionIntent = PendingIntent.getBroadcast(activity,0,response,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        } catch (RuntimeException e) {
            resultMessage = "USB erişim izni için sistem hizmeti hazırlanamadı.";
        }
    }

    void start() {
        if (destroyed || running) return;
        running = true;
        refresh();
        handler.postDelayed(poll,1500);
    }

    void stop() {
        running = false;
        handler.removeCallbacks(poll);
    }

    void destroy() {
        stop();
        destroyed = true;
        if (chooser != null) chooser.dismiss();
        if (dialog != null) dialog.dismiss();
        if (permissionIntent != null) permissionIntent.cancel();
        if (receiverRegistered) {
            try { activity.unregisterReceiver(permissionReceiver); }
            catch (IllegalArgumentException ignored) { }
            receiverRegistered = false;
        }
    }

    private Scan scan() {
        Scan scan = new Scan();
        try {
            Intent battery = activity.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            scan.usbPower = battery != null &&
                    (battery.getIntExtra(BatteryManager.EXTRA_PLUGGED,0) & BatteryManager.BATTERY_PLUGGED_USB) != 0;
            if (!supportsHost || manager == null) return scan;
            scan.devices.addAll(manager.getDeviceList().values());
            scan.devices.sort(Comparator.comparing(UsbPrinterConnection::deviceLabel));
            for (UsbDevice device : scan.devices) if (isPrinter(device)) scan.printers.add(device);
        } catch (RuntimeException e) {
            scan.readFailed = true;
        }
        return scan;
    }

    private static boolean isPrinter(UsbDevice device) {
        if (device.getDeviceClass() == UsbConstants.USB_CLASS_PRINTER) return true;
        for (int i=0;i<device.getInterfaceCount();i++) {
            if (device.getInterface(i).getInterfaceClass() == UsbConstants.USB_CLASS_PRINTER) return true;
        }
        return false;
    }

    private static String deviceLabel(UsbDevice device) {
        String label = device.getProductName();
        if (label == null || label.trim().isEmpty()) label = "USB aygıtı";
        label = label.replaceAll("[\\p{Cntrl}]", " ").trim();
        if (label.length()>100) label=label.substring(0,100);
        return label + String.format(Locale.ROOT," (%04X:%04X)",device.getVendorId(),device.getProductId());
    }

    private static UsbDevice findPrinter(Scan scan,String name) {
        if (name == null) return null;
        for (UsbDevice item:scan.printers) if (name.equals(item.getDeviceName())) return item;
        return null;
    }

    private void refresh() {
        if (destroyed) return;
        Scan scan = scan();
        if (verifiedDeviceName != null) {
            UsbDevice verified = findPrinter(scan,verifiedDeviceName);
            boolean stillAccessible = false;
            try { stillAccessible = verified != null && manager.hasPermission(verified); }
            catch (RuntimeException ignored) { }
            if (!stillAccessible && !scan.readFailed) {
                verifiedDeviceName = null;
                resultMessage = "Önceki USB bağlantısı kesildi.";
            }
        }
        // Do not leave an obsolete consent request in the controls after unplugging the device.
        if (pendingDeviceName != null && !scan.readFailed && findPrinter(scan,pendingDeviceName)==null) {
            pendingDeviceName = null;
            resultMessage = "USB yazıcı bağlantısı kesildi.";
        }
        String summary;
        if (!supportsHost || manager == null) summary = "USB host kullanılamıyor";
        else if (scan.readFailed) summary = "USB durumu okunamadı";
        else if (verifiedDeviceName != null) summary = "Yazıcı erişimi doğrulandı";
        else if (!scan.printers.isEmpty()) summary = scan.printers.size()+" USB yazıcı algılandı";
        else if (!scan.devices.isEmpty()) summary = "USB bağlı, yazıcı arabirimi yok";
        else if (scan.usbPower) summary = "Güç var, veri aygıtı yok";
        else summary = "USB veri aygıtı yok";
        String label = "USB bağlantısı · "+summary;
        if (!label.contentEquals(statusView.getText())) statusView.setText(label);
        if (dialog != null && dialog.isShowing()) {
            String message = details(scan);
            if (!message.equals(lastDialogText)) {
                dialog.setMessage(message);
                lastDialogText = message;
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(
                    !scan.printers.isEmpty() && pendingDeviceName==null && permissionIntent!=null);
        }
    }

    private String details(Scan scan) {
        StringBuilder b = new StringBuilder();
        if (!supportsHost || manager==null) b.append("Bu cihazda USB host hizmeti kullanılamıyor.");
        else if (scan.readFailed) b.append("USB durumu okunamadı. Kabloyu yeniden takıp deneyin.");
        else if (scan.devices.isEmpty()) {
            if (scan.usbPower) b.append("Telefon USB üzerinden güç alıyor. ");
            b.append("Android tarafından USB veri aygıtı algılanmadı.");
        } else {
            b.append("Algılanan USB aygıtları:");
            for (UsbDevice device:scan.devices) b.append("\n• ").append(deviceLabel(device))
                    .append(isPrinter(device)?" — yazıcı arabirimi":" — standart yazıcı arabirimi yok");
        }
        if (pendingDeviceName != null) b.append("\n\nAndroid USB erişim izni bekleniyor…");
        if (!resultMessage.isEmpty()) b.append("\n\n").append(resultMessage);
        b.append("\n\nUSB bağlanma, algılanan yazıcıya erişmek için Android'in cihaz iznini ister ve USB bağlantısını test eder.");
        b.append("\n\nTelefon yalnızca şarj gösteriyorsa, bildirim panelindeki USB bildirimine dokunun. USB denetimi seçeneği varsa Bu cihaz'ı seçin. OTG veri adaptörü ve yazıcı veri kablosu kullanın. Seçenek görünmüyorsa veya değişmiyorsa uygulama USB rolünü zorlayamaz.");
        b.append("\n\nUSB erişiminin doğrulanması baskı desteği anlamına gelmez. Yazdırmak için yazıcınızın uyumlu Android hizmetinde görünmesi gerekir.");
        return b.toString();
    }

    private void showDialog() {
        if (destroyed || (dialog != null && dialog.isShowing())) return;
        Scan scan = scan();
        lastDialogText = details(scan);
        AlertDialog shown = new AlertDialog.Builder(activity)
                .setTitle("USB bağlantısı")
                .setMessage(lastDialogText)
                .setPositiveButton("USB bağlanma",null)
                .setNegativeButton("Kapat",null)
                .create();
        dialog = shown;
        shown.setOnDismissListener(d -> { if (dialog==shown) dialog=null; });
        shown.show();
        shown.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> selectPrinter());
        refresh();
    }

    private void selectPrinter() {
        Scan scan = scan();
        if (pendingDeviceName != null) return;
        if (scan.printers.isEmpty()) {
            resultMessage = "USB yazıcı algılanmadı.";
            refresh();
            return;
        }
        if (scan.printers.size()==1) {
            connect(scan.printers.get(0));
            return;
        }
        if (chooser!=null && chooser.isShowing()) return;
        String[] labels = new String[scan.printers.size()];
        for (int i=0;i<labels.length;i++) labels[i]=deviceLabel(scan.printers.get(i));
        AlertDialog list = new AlertDialog.Builder(activity)
                .setTitle("USB yazıcı seç")
                .setItems(labels,(d,which)->connect(scan.printers.get(which)))
                .setNegativeButton("Vazgeç",null).create();
        chooser = list;
        list.setOnDismissListener(d->{if(chooser==list)chooser=null;});
        list.show();
    }

    private void connect(UsbDevice choice) {
        if (destroyed || pendingDeviceName != null) return;
        UsbDevice device = findPrinter(scan(),choice.getDeviceName());
        if (device == null) {
            resultMessage="USB yazıcı bağlantısı kesildi.";
            refresh();
            return;
        }
        try {
            if (manager.hasPermission(device)) {
                verifyAccess(device);
            } else if (receiverRegistered && permissionIntent != null) {
                resultMessage="";
                pendingDeviceName=device.getDeviceName();
                manager.requestPermission(device,permissionIntent);
            } else {
                resultMessage="USB izin hizmeti kullanılamıyor.";
            }
        } catch (RuntimeException e) {
            pendingDeviceName=null;
            resultMessage="USB bağlantısı başlatılamadı.";
        }
        refresh();
    }

    private void verifyAccess(UsbDevice device) {
        UsbDeviceConnection connection = null;
        try {
            connection = manager.openDevice(device);
            if (connection == null) {
                verifiedDeviceName=null;
                resultMessage="USB yazıcı açılmadı. Kabloyu ve sistem iznini kontrol edin.";
            } else {
                // Opening and closing tests access; no endpoint is claimed and no data is sent.
                verifiedDeviceName=device.getDeviceName();
                resultMessage=deviceLabel(device)+" — USB erişimi doğrulandı. Yazdırma hizmeti desteği ayrıca gerekir.";
            }
        } catch (RuntimeException e) {
            verifiedDeviceName=null;
            resultMessage="USB erişimi doğrulanamadı.";
        } finally {
            if (connection!=null) connection.close();
        }
    }
}
