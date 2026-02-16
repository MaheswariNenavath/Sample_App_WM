package com.example.sample_apps;

public class WeighingMachineModel {

    private String machineName;
    private int baudRate;
    private String serialPort;
    private String weightValue;

    public WeighingMachineModel(String machineName, int baudRate, String serialPort) {
        this.machineName = machineName;
        this.baudRate = baudRate;
        this.serialPort = serialPort;
    }

    public String getMachineName() {
        return machineName;
    }

    public int getBaudRate() {
        return baudRate;
    }

    public String getSerialPort(String port) {
        return serialPort;
    }

    public String getWeightValue() {
        return weightValue;
    }

    public void setWeightValue(String weightValue) {
        this.weightValue = weightValue;
    }
}

