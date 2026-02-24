package com.example.sample_apps;

import android.os.Bundle;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

public class SecondActivity extends AppCompatActivity {

    private TextView txtWeightSecond;
    private ImageButton btnRefreshSecond;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.second_activity);

        txtWeightSecond = findViewById(R.id.txtWeightSecond);
        btnRefreshSecond = findViewById(R.id.btnRefreshSecond);

        updateWeight();

        btnRefreshSecond.setOnClickListener(v -> {
            updateWeight();
        });
    }

    private void updateWeight() {

        if (MachineHolder.machine != null) {

            String latestWeight =
                    MachineHolder.machine.getWeightValue();

            if (latestWeight != null) {
                txtWeightSecond.setText("Live Weight: " + latestWeight);
            }
        } else {
            txtWeightSecond.setText("Machine Not Connected");
        }
    }
}