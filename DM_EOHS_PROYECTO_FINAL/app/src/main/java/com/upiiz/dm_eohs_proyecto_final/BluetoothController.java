package com.upiiz.dm_eohs_proyecto_final;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.io.OutputStream;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

public final class BluetoothController {

    public static final String DEVICE_NAME = "Carrito_ESP32";
    public static final UUID SPP_UUID =
            UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    public enum State {
        DISCONNECTED,
        CONNECTING,
        CONNECTED
    }

    public interface Listener {
        void onStateChanged(State state);

        void onError(String message);
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private volatile BluetoothSocket socket;
    private volatile OutputStream outputStream;
    private volatile State state = State.DISCONNECTED;
    private volatile Listener listener;

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public State getState() {
        return state;
    }

    public boolean isConnected() {
        return state == State.CONNECTED && outputStream != null;
    }

    public void connect(final BluetoothDevice device) {
        if (device == null || state != State.DISCONNECTED) {
            return;
        }

        updateState(State.CONNECTING);

        try {
            executor.execute(() -> {
                try {
                    BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                    if (adapter != null && adapter.isEnabled()) {
                        adapter.cancelDiscovery();
                    }
                } catch (SecurityException ignored) {
                }

                try {
                    BluetoothSocket newSocket = device.createRfcommSocketToServiceRecord(SPP_UUID);
                    socket = newSocket;
                    newSocket.connect();
                    outputStream = newSocket.getOutputStream();
                    updateState(State.CONNECTED);
                } catch (IOException | SecurityException e) {
                    closeResources();
                    updateState(State.DISCONNECTED);
                    notifyError("No se pudo conectar con " + describeDevice(device)
                            + ". Verifica que el carrito esté encendido y emparejado.");
                }
            });
        } catch (RejectedExecutionException e) {
            updateState(State.DISCONNECTED);
            notifyError("El controlador Bluetooth está cerrado.");
        }
    }

    public void sendCommand(final char command) {
        if (!isConnected()) {
            return;
        }

        try {
            executor.execute(() -> {
                OutputStream output = outputStream;
                if (output == null || state != State.CONNECTED) {
                    return;
                }

                try {
                    output.write(command);
                    output.flush();
                } catch (IOException | RuntimeException e) {
                    closeResources();
                    updateState(State.DISCONNECTED);
                    notifyError("Se perdió la conexión con el carrito.");
                }
            });
        } catch (RejectedExecutionException ignored) {
        }
    }

    public void disconnect() {
        try {
            executor.execute(() -> {
                writeStopInternal();
                closeResources();
                updateState(State.DISCONNECTED);
            });
        } catch (RejectedExecutionException e) {
            closeResources();
            updateState(State.DISCONNECTED);
        }
    }

    public void close() {
        listener = null;

        if (state == State.CONNECTING) {
            closeSocketOnly();
        }

        try {
            executor.execute(() -> {
                writeStopInternal();
                closeResources();
                updateState(State.DISCONNECTED);
            });
        } catch (RejectedExecutionException ignored) {
            closeResources();
        } finally {
            executor.shutdown();
        }
    }

    private void writeStopInternal() {
        OutputStream output = outputStream;
        if (output == null) {
            return;
        }

        try {
            output.write('S');
            output.flush();
        } catch (IOException | RuntimeException ignored) {
        }
    }

    private void closeSocketOnly() {
        BluetoothSocket current = socket;
        if (current == null) {
            return;
        }

        try {
            current.close();
        } catch (IOException ignored) {
        }
    }

    private void closeResources() {
        OutputStream output = outputStream;
        outputStream = null;
        if (output != null) {
            try {
                output.close();
            } catch (IOException ignored) {
            }
        }

        BluetoothSocket current = socket;
        socket = null;
        if (current != null) {
            try {
                current.close();
            } catch (IOException ignored) {
            }
        }
    }

    private void updateState(final State newState) {
        state = newState;
        if (listener == null) {
            return;
        }

        mainHandler.post(() -> {
            Listener current = listener;
            if (current != null && state == newState) {
                current.onStateChanged(newState);
            }
        });
    }

    private void notifyError(final String message) {
        if (listener == null) {
            return;
        }

        mainHandler.post(() -> {
            Listener current = listener;
            if (current != null) {
                current.onError(message);
            }
        });
    }

    private String describeDevice(BluetoothDevice device) {
        try {
            String name = device.getName();
            if (name != null && !name.trim().isEmpty()) {
                return name;
            }
            return device.getAddress();
        } catch (SecurityException e) {
            return "el carrito";
        }
    }
}
