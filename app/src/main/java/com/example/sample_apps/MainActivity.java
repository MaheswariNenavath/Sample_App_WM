package com.example.sample_apps;

import android.app.PendingIntent;
import android.content.*;
import android.hardware.usb.*;
import android.os.Bundle;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;

import com.hoho.android.usbserial.driver.*;
import com.hoho.android.usbserial.util.SerialInputOutputManager;

import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import android_serialport_api.SerialPort;

public class MainActivity extends AppCompatActivity {

    private static final String ACTION_USB_PERMISSION =
            "com.example.sample_apps.USB_PERMISSION";

    Spinner spinnerPort, spinnerRate;
    Button btnConnect, btnSave;
    TextView txtWeight;

    private UsbSerialPort usbSerialPort;
    private SerialPort rs232Port;
    private SerialInputOutputManager usbIoManager;
    private ExecutorService executor = Executors.newSingleThreadExecutor();
    private WeighingMachineModel machine;
    private boolean isConnected = false;
    private boolean isUsbMode = false;

    private StringBuilder buffer = new StringBuilder();

    private String[] ports = {
            "/dev/ttyS0",
            "/dev/ttyS1",
            "/dev/ttyS3",
            "/dev/ttyS5",
            "/dev/ttyS6",
            "/dev/ttyHS1"
    };

    // ================= ON CREATE =================
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        spinnerPort = findViewById(R.id.spinnerPort);
        spinnerRate = findViewById(R.id.spinnerRate);
        btnConnect = findViewById(R.id.btnConnect);
        btnSave = findViewById(R.id.btnSave);
        txtWeight = findViewById(R.id.txtWeight);


        MachineHolder.machine = machine;

        spinnerPort.setAdapter(new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item, ports));

        spinnerRate.setAdapter(new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item,
                Arrays.asList(9600, 19200, 4800)));


        btnConnect.setOnClickListener(v -> connectDevice());
        btnSave.setOnClickListener(v -> saveWeight());

        // 🔥 IMPORTANT: listen for attach + detach
        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_USB_PERMISSION);
        filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        filter.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
        registerReceiver(usbReceiver, filter);
    }

    // ================= CONNECT BUTTON =================
    private void connectDevice() {

        disconnectDevice(); // reset first

        String selectedPort = spinnerPort.getSelectedItem().toString();
        int selectedBaud = Integer.parseInt(spinnerRate.getSelectedItem().toString());

        // ✅ CREATE MODEL HERE
        machine = new WeighingMachineModel("Weighing Machine", selectedBaud, selectedPort);

        // ✅ STORE GLOBALLY
        MachineHolder.machine = machine;

        try {

            if (selectedPort.equals("/dev/ttyS0")) {

                connectUSBFlow(selectedBaud);
                isUsbMode = true;

            } else {

                connectRS232(selectedPort, selectedBaud);
                isUsbMode = false;
                isConnected = true;
            }

        } catch (Exception e) {

            isConnected = false;

            Toast.makeText(this,
                    "Connection Failed: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    // ================= DISCONNECT =================
    private void disconnectDevice() {

        isConnected = false;
        buffer.setLength(0);

        try {
            if (usbIoManager != null) {
                usbIoManager.stop();
                usbIoManager = null;
            }
        } catch (Exception ignored) {}

        try {
            if (usbSerialPort != null) {
                usbSerialPort.close();
                usbSerialPort = null;
            }
        } catch (Exception ignored) {}

        try {
            if (rs232Port != null) {
                rs232Port.close();
                rs232Port = null;
            }
        } catch (Exception ignored) {}

        txtWeight.setText("Weight: 0.000");
    }


    // ================= USB FLOW =================
    private void connectUSBFlow(int baudRate) {

        UsbManager manager =
                (UsbManager) getSystemService(Context.USB_SERVICE);

        HashMap<String, UsbDevice> deviceList =
                manager.getDeviceList();

        if (deviceList.isEmpty()) {
            Toast.makeText(this,
                    "No USB Device Found",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        UsbDevice targetDevice = null;

        for (UsbDevice device : deviceList.values()) {

            UsbSerialDriver driver =
                    UsbSerialProber.getDefaultProber()
                            .probeDevice(device);

            if (driver != null) {
                targetDevice = device;
                break;  // ✅ FOUND REAL SERIAL DEVICE
            }
        }

        if (targetDevice == null) {

            Toast.makeText(this,
                    "No Supported Serial Device Found",
                    Toast.LENGTH_LONG).show();
            return;
        }

        if (!manager.hasPermission(targetDevice)) {

            PendingIntent permissionIntent =
                    PendingIntent.getBroadcast(
                            this,
                            0,
                            new Intent(ACTION_USB_PERMISSION),
                            PendingIntent.FLAG_IMMUTABLE
                    );

            manager.requestPermission(targetDevice, permissionIntent);
            return;
        }

        connectUSB(targetDevice, baudRate);
    }

    // ================= USB CONNECT =================
    private void connectUSB(UsbDevice device, int baudRate) {

        try {

            UsbManager manager =
                    (UsbManager) getSystemService(Context.USB_SERVICE);

            UsbSerialDriver driver =
                    UsbSerialProber.getDefaultProber()
                            .probeDevice(device);

            if (driver == null) {

                // 🔥 Manual chip detection
                int vendorId = device.getVendorId();
                int productId = device.getProductId();

                if (vendorId == 0x1A86 && productId == 0x7523) {
                    driver = new Ch34xSerialDriver(device);
                }
                else if (vendorId == 0x0403 && productId == 0x6001) {
                    driver = new FtdiSerialDriver(device);
                }
                else if (vendorId == 0x067B && productId == 0x2303) {
                    driver = new ProlificSerialDriver(device);
                }
                else {
                    Toast.makeText(this,
                            "Unsupported USB Device\nVID:"
                                    + vendorId + " PID:" + productId,
                            Toast.LENGTH_LONG).show();
                    return;
                }
            }

            UsbDeviceConnection connection =
                    manager.openDevice(device);

            if (connection == null) {
                Toast.makeText(this,
                        "Cannot open USB connection",
                        Toast.LENGTH_SHORT).show();
                return;
            }

            usbSerialPort = driver.getPorts().get(0);
            usbSerialPort.open(connection);

            usbSerialPort.setParameters(
                    baudRate,
                    8,
                    UsbSerialPort.STOPBITS_1,
                    UsbSerialPort.PARITY_NONE);

            startUsbReading();

            isConnected = true;

            Toast.makeText(this,
                    "USB Connected",
                    Toast.LENGTH_SHORT).show();

        } catch (Exception e) {

            e.printStackTrace();

            Toast.makeText(this,
                    "USB Error: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    // ================= USB READ =================
    private void startUsbReading() {

        usbIoManager = new SerialInputOutputManager(
                usbSerialPort,
                new SerialInputOutputManager.Listener() {

                    @Override
                    public void onNewData(byte[] data) {

                        final String incoming = new String(data);

                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                processIncomingData(incoming);
                            }
                        });
                    }

                    @Override
                    public void onRunError(Exception e) {

                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                txtWeight.setText("Weight: 0.000");
                            }
                        });
                    }
                });

        executor.submit(usbIoManager);
    }

    // ================= RS232 CONNECT =================
    private void connectRS232(String portPath,
                              int baudRate) throws Exception {

        File device = new File(portPath);
        rs232Port = new SerialPort(device, baudRate, 0);

        startRs232Reading();
    }

    // ================= RS232 READ =================
    private void startRs232Reading() {

        new Thread(() -> {

            try {

                InputStream in = rs232Port.getInputStream();
                byte[] bufferData = new byte[64];

                while (isConnected) {

                    int len = in.read(bufferData);

                    if (len == -1) {
                        throw new IOException("Stream closed");
                    }

                    if (len > 0) {

                        String incoming =
                                new String(bufferData, 0, len);

                        runOnUiThread(() ->
                                processIncomingData(incoming));
                    }
                }

            } catch (Exception e) {

                runOnUiThread(() -> {
                    txtWeight.setText("Weight: 0.000");  // ✅ RESET WEIGHT
                    Toast.makeText(MainActivity.this,
                            "RS232 Disconnected",
                            Toast.LENGTH_SHORT).show();
                });

                isConnected = false;
            }

        }).start();
    }


    // ================= PROCESS DATA =================
    private void processIncomingData(String incoming) {

        buffer.append(incoming);

        while (buffer.toString().contains("\n")) {

            int index = buffer.indexOf("\n");
            String line = buffer.substring(0, index).trim();
            buffer.delete(0, index + 1);

            line = line.replaceAll("[^0-9.]", "");
            if (line.isEmpty()) return;

            try {

                double weight = Double.parseDouble(line);

                if (!line.contains(".")) {
                    weight = weight / 1000;
                }

                // ✅ Format weight as String
                String formattedWeight =
                        String.format(Locale.US, "%.3f", weight);

                // ✅ Update UI
                txtWeight.setText("Weight: " + formattedWeight);

                // ✅ Update Model safely
                if (MachineHolder.machine != null) {
                    MachineHolder.machine.setWeightValue(formattedWeight);
                }

            } catch (Exception ignored) {}
        }
    }

    // ================= SAVE =================
    private void saveWeight() {

        if (MachineHolder.machine == null) {
            Toast.makeText(this,
                    "Machine not initialized",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        String weight = MachineHolder.machine.getWeightValue();

        if (weight == null || weight.equals("0.000")) {
            Toast.makeText(this,
                    "No weight to save",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        Toast.makeText(this,
                "Saved Weight: " + weight + " Kg",
                Toast.LENGTH_LONG).show();

        Intent intent =
                new Intent(MainActivity.this, SecondActivity.class);

        startActivity(intent);
    }

    // ================= USB RECEIVER =================
    private final BroadcastReceiver usbReceiver =
            new BroadcastReceiver() {

                @Override
                public void onReceive(Context context, Intent intent) {

                    String action = intent.getAction();

                    if (ACTION_USB_PERMISSION.equals(action)) {

                        UsbDevice device =
                                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);

                        if (intent.getBooleanExtra(
                                UsbManager.EXTRA_PERMISSION_GRANTED, false)) {

                            if (device != null) {

                                int baud = Integer.parseInt(
                                        spinnerRate.getSelectedItem().toString());

                                connectUSB(device, baud);
                            }
                        }
                    }
                    else if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(action)) {

                        Toast.makeText(context,
                                "USB Disconnected",
                                Toast.LENGTH_SHORT).show();

                        disconnectDevice();
                    }
                    else if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(action)) {

                        Toast.makeText(context,
                                "USB Connected",
                                Toast.LENGTH_SHORT).show();

                        int baud = Integer.parseInt(
                                spinnerRate.getSelectedItem().toString());

                        connectUSBFlow(baud);
                    }
                }
            };

    // ================= CLEANUP =================
    @Override
    protected void onDestroy() {
        super.onDestroy();
        disconnectDevice();
        unregisterReceiver(usbReceiver);
    }
}