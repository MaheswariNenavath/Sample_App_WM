package com.example.sample_apps;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.hardware.usb.*;
import android.media.Image;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.hoho.android.usbserial.driver.*;
import com.hoho.android.usbserial.util.SerialInputOutputManager;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private TextView txtWeight;
    private Button btnSave;
    private ImageButton txtRefresh;
    private Spinner spinnerPort;

    private UsbManager usbManager;
    private UsbSerialPort serialPort;
    private SerialInputOutputManager usbIoManager;
    private ExecutorService executor;
    private String currentWeight = "0.00";

    private static final int BAUD_RATE = 9600;
    private StringBuilder buffer = new StringBuilder();

    private WeighingMachineModel machine;
    private String[] ports = {"/dev/ttyS0","/dev/ttyS1","/dev/ttyS3","/dev/ttyS5"};
    // private String[] baudRates = {"4800","9600","19200"}; /* private static final int BAUD_RATE = 9600;

    @SuppressLint("MissingInflatedId")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        txtWeight = findViewById(R.id.txtWeight);
        btnSave = findViewById(R.id.btnSave);
        txtRefresh = findViewById(R.id.txtRefresh);
        spinnerPort = findViewById(R.id.spinnerPort);

        usbManager = (UsbManager) getSystemService(USB_SERVICE);
        executor = Executors.newSingleThreadExecutor();

        machine = new WeighingMachineModel("HMS 30KG", 9600, "USB");
        MachineHolder.machine = machine;

        spinnerPort.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, ports));

        spinnerPort.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                machine.getSerialPort(ports[position]);
                }

            @Override
            public void onNothingSelected(AdapterView<?> adapterView) {

            }
        });

        txtRefresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                connectWeighingMachine();
            }

        });


        btnSave.setOnClickListener(v -> saveWeight());
    }

    private void saveWeight() {
        String weight = machine.getWeightValue();

        if (weight == null || weight.equals("0.00") || weight.isEmpty()) {
            Toast.makeText(this, "No weight to save", Toast.LENGTH_SHORT).show();
            return;
        }

        Toast.makeText(this, "Saved Weight: " + weight + " Kg", Toast.LENGTH_LONG).show();

        Intent intent = new Intent(MainActivity.this, SecondActivity.class);
        //intent.putExtra("weight", weight);
        startActivity(intent);


        // You can also store in database here
    }

    private void connectWeighingMachine() {

        List<UsbSerialDriver> drivers =
                UsbSerialProber.getDefaultProber().findAllDrivers(usbManager);

        if (drivers.isEmpty()) {
            txtWeight.setText("No USB Device Found");
            return;
        }

        UsbSerialDriver driver = drivers.get(0);
        UsbDeviceConnection connection =
                usbManager.openDevice(driver.getDevice());

        if (connection == null) {
            txtWeight.setText("Permission Denied");
            return;
        }

        serialPort = driver.getPorts().get(0);

        try {
            serialPort.open(connection);

            serialPort.setParameters(machine.getBaudRate(), 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE);

            startReading();

        } catch (Exception e) {
            txtWeight.setText("Error: " + e.getMessage());
        }
    }

    private void startReading() {

        usbIoManager = new SerialInputOutputManager(serialPort,
                new SerialInputOutputManager.Listener() {

                    @Override
                    public void onNewData(byte[] data) {

                        runOnUiThread(() -> {

                            String incoming = new String(data);
                            buffer.append(incoming);

                            // Wait until full line received
                            if (buffer.toString().contains("\n")) {

                                String fullData = buffer.toString().trim();
                                buffer.setLength(0); // clear buffer

                                // Extract only numeric value
                                String weight = fullData.replaceAll("[^0-9.]", "");

                                if (!weight.isEmpty()) {
                                    machine.setWeightValue(weight);
                                 //   currentWeight = weight;
                                    txtWeight.setText(weight);  // Only full value
                                }
                            }
                        });
                    }

                    @Override
                    public void onRunError(Exception e) {
                        txtWeight.setText("Connection Lost");
                    }
                });

        executor.submit(usbIoManager);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        if (usbIoManager != null)
            usbIoManager.stop();

        try {
            if (serialPort != null)
                serialPort.close();
        } catch (Exception ignored) {}
    }
}

