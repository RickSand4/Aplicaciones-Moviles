package com.upiiz.dm_eohs_proyecto_final;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.appcompat.widget.AppCompatImageButton;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends AppCompatActivity {

    private static final int SPEED_MAX_LEVEL = 10;
    private static final int SPEED_INITIAL_LEVEL = 6;
    private static final char STOP_COMMAND = 'S';

    private BluetoothAdapter bluetoothAdapter;
    private BluetoothController bluetoothController;

    private View statusDot;
    private TextView statusText;
    private AppCompatButton connectButton;
    private SeekBar speedSeekBar;
    private TextView speedValueText;
    private AppCompatImageButton forwardButton;
    private AppCompatImageButton backwardButton;
    private AppCompatImageButton leftButton;
    private AppCompatImageButton rightButton;
    private AppCompatButton stopButton;

    private final List<HoldTouchListener> holdListeners = new ArrayList<>();
    private int speedLevel = SPEED_INITIAL_LEVEL;

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(),
                    result -> {
                        if (allGranted(result)) {
                            continueConnectFlow();
                        } else {
                            showPermissionDialog();
                        }
                    });

    private final ActivityResultLauncher<Intent> enableBluetoothLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        if (isBluetoothEnabled()) {
                            showDeviceDialog();
                        } else {
                            Toast.makeText(this, R.string.bluetooth_disabled,
                                    Toast.LENGTH_LONG).show();
                        }
                    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        setupWindow();

        BluetoothManager bluetoothManager =
                (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
        bluetoothAdapter = bluetoothManager != null ? bluetoothManager.getAdapter() : null;

        bluetoothController = new BluetoothController();
        bluetoothController.setListener(new BluetoothController.Listener() {
            @Override
            public void onStateChanged(BluetoothController.State state) {
                updateConnectionUi(state);
            }

            @Override
            public void onError(String message) {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                }
            }
        });

        bindViews();
        applyWindowInsets(findViewById(R.id.rootLayout));
        setupSpeedControl();
        setupControls();
        connectButton.setOnClickListener(view -> onConnectButtonClicked());
        updateSpeedLabel();
        updateConnectionUi(bluetoothController.getState());

        if (bluetoothAdapter == null) {
            Toast.makeText(this, R.string.bluetooth_unavailable, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        for (HoldTouchListener listener : holdListeners) {
            listener.reset();
        }
        sendStop();
    }

    @Override
    protected void onDestroy() {
        if (bluetoothController != null) {
            bluetoothController.close();
        }
        super.onDestroy();
    }

    private void setupWindow() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(false);
        controller.hide(WindowInsetsCompat.Type.systemBars());
    }

    private void bindViews() {
        statusDot = findViewById(R.id.statusDot);
        statusText = findViewById(R.id.statusText);
        connectButton = findViewById(R.id.connectButton);
        speedSeekBar = findViewById(R.id.speedSeekBar);
        speedValueText = findViewById(R.id.speedValueText);
        forwardButton = findViewById(R.id.btnForward);
        backwardButton = findViewById(R.id.btnBackward);
        leftButton = findViewById(R.id.btnLeft);
        rightButton = findViewById(R.id.btnRight);
        stopButton = findViewById(R.id.btnStop);
    }

    private void applyWindowInsets(View root) {
        final int initialLeft = root.getPaddingLeft();
        final int initialTop = root.getPaddingTop();
        final int initialRight = root.getPaddingRight();
        final int initialBottom = root.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets cutout = windowInsets.getInsets(WindowInsetsCompat.Type.displayCutout());
            view.setPadding(
                    initialLeft + Math.max(bars.left, cutout.left),
                    initialTop + Math.max(bars.top, cutout.top),
                    initialRight + Math.max(bars.right, cutout.right),
                    initialBottom + Math.max(bars.bottom, cutout.bottom));
            return windowInsets;
        });
    }

    private void setupSpeedControl() {
        speedSeekBar.setMax(SPEED_MAX_LEVEL);
        speedSeekBar.setProgress(speedLevel);
        speedSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) {
                    return;
                }
                speedLevel = progress;
                updateSpeedLabel();
                if (bluetoothController.isConnected()) {
                    bluetoothController.sendCommand(speedCommandFor(progress));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
    }

    private void updateSpeedLabel() {
        int percentage = speedLevel * 10;
        if (speedLevel == SPEED_MAX_LEVEL) {
            speedValueText.setText(R.string.speed_level_max);
        } else {
            speedValueText.setText(getString(R.string.speed_level_format,
                    speedLevel, percentage));
        }
    }

    private char speedCommandFor(int level) {
        if (level >= SPEED_MAX_LEVEL) {
            return 'q';
        }
        return (char) ('0' + Math.max(0, level));
    }

    private void setupControls() {
        addHoldControl(forwardButton, 'F');
        addHoldControl(backwardButton, 'B');
        addHoldControl(leftButton, 'R');
        addHoldControl(rightButton, 'L');

        stopButton.setOnClickListener(view -> {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            sendStop();
        });
    }

    private void addHoldControl(View button, char command) {
        HoldTouchListener listener = new HoldTouchListener(button, command);
        holdListeners.add(listener);
        button.setOnTouchListener(listener);
    }

    private boolean isInside(View view, MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        return x >= 0 && y >= 0 && x <= view.getWidth() && y <= view.getHeight();
    }

    private void sendCommand(char command) {
        if (bluetoothController != null) {
            bluetoothController.sendCommand(command);
        }
    }

    private void sendStop() {
        sendCommand(STOP_COMMAND);
    }

    private void onConnectButtonClicked() {
        BluetoothController.State state = bluetoothController.getState();
        if (state == BluetoothController.State.CONNECTED) {
            bluetoothController.disconnect();
            return;
        }
        if (state == BluetoothController.State.CONNECTING) {
            return;
        }
        if (!hasRequiredPermissions()) {
            permissionLauncher.launch(requiredPermissions());
            return;
        }
        continueConnectFlow();
    }

    private void continueConnectFlow() {
        if (bluetoothAdapter == null) {
            Toast.makeText(this, R.string.bluetooth_unavailable, Toast.LENGTH_LONG).show();
            return;
        }
        if (!isBluetoothEnabled()) {
            try {
                enableBluetoothLauncher.launch(
                        new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
            } catch (SecurityException e) {
                showPermissionDialog();
            }
            return;
        }
        showDeviceDialog();
    }

    private boolean isBluetoothEnabled() {
        if (bluetoothAdapter == null) {
            return false;
        }
        try {
            return bluetoothAdapter.isEnabled();
        } catch (SecurityException e) {
            return false;
        }
    }

    private String[] requiredPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return new String[]{
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN
            };
        }
        return new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }

    private boolean hasRequiredPermissions() {
        for (String permission : requiredPermissions()) {
            if (ContextCompat.checkSelfPermission(this, permission)
                    != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    private boolean allGranted(Map<String, Boolean> results) {
        if (results == null || results.isEmpty()) {
            return false;
        }
        for (Boolean granted : results.values()) {
            if (!Boolean.TRUE.equals(granted)) {
                return false;
            }
        }
        return true;
    }

    private void showPermissionDialog() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.permissions_title)
                .setMessage(R.string.permissions_message)
                .setPositiveButton(R.string.open_app_settings,
                        (dialog, which) -> openAppSettings())
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void openAppSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.fromParts("package", getPackageName(), null));
        startActivity(intent);
    }

    private void showDeviceDialog() {
        if (bluetoothAdapter == null) {
            return;
        }

        Set<BluetoothDevice> bondedDevices;
        try {
            bondedDevices = bluetoothAdapter.getBondedDevices();
        } catch (SecurityException e) {
            showPermissionDialog();
            return;
        }

        if (bondedDevices == null || bondedDevices.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.devices_title)
                    .setMessage(R.string.devices_empty)
                    .setPositiveButton(R.string.open_bluetooth_settings,
                            (dialog, which) -> openBluetoothSettings())
                    .setNegativeButton(R.string.cancel, null)
                    .show();
            return;
        }

        List<BluetoothDevice> devices = new ArrayList<>(bondedDevices);
        Collections.sort(devices, (first, second) -> {
            boolean firstIsCar =
                    BluetoothController.DEVICE_NAME.equals(safeDeviceName(first));
            boolean secondIsCar =
                    BluetoothController.DEVICE_NAME.equals(safeDeviceName(second));
            if (firstIsCar != secondIsCar) {
                return firstIsCar ? -1 : 1;
            }
            return safeDeviceName(first).compareToIgnoreCase(safeDeviceName(second));
        });

        DeviceAdapter adapter = new DeviceAdapter(devices);
        new AlertDialog.Builder(this)
                .setTitle(R.string.devices_title)
                .setAdapter(adapter,
                        (dialog, which) -> connectToDevice(devices.get(which)))
                .setNeutralButton(R.string.bluetooth_settings,
                        (dialog, which) -> openBluetoothSettings())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void connectToDevice(BluetoothDevice device) {
        if (device == null || bluetoothController == null) {
            return;
        }
        bluetoothController.connect(device);
    }

    private void openBluetoothSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        } catch (RuntimeException e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private String safeDeviceName(BluetoothDevice device) {
        if (device == null) {
            return getString(R.string.unknown_device);
        }
        try {
            String name = device.getName();
            if (name != null && !name.trim().isEmpty()) {
                return name;
            }
            String address = device.getAddress();
            return address != null ? address : getString(R.string.unknown_device);
        } catch (SecurityException e) {
            return getString(R.string.unknown_device);
        }
    }

    private String safeDeviceAddress(BluetoothDevice device) {
        if (device == null) {
            return "";
        }
        try {
            String address = device.getAddress();
            return address != null ? address : "";
        } catch (SecurityException e) {
            return "";
        }
    }

    private void updateConnectionUi(BluetoothController.State state) {
        int colorRes;
        int buttonTextRes;

        switch (state) {
            case CONNECTED:
                statusText.setText(R.string.status_connected);
                colorRes = R.color.status_connected;
                buttonTextRes = R.string.disconnect;
                connectButton.setEnabled(true);
                connectButton.setAlpha(1f);
                setControlsEnabled(true);
                bluetoothController.sendCommand(speedCommandFor(speedLevel));
                break;
            case CONNECTING:
                statusText.setText(R.string.status_connecting);
                colorRes = R.color.status_connecting;
                buttonTextRes = R.string.connecting;
                connectButton.setEnabled(false);
                connectButton.setAlpha(0.6f);
                setControlsEnabled(false);
                break;
            case DISCONNECTED:
            default:
                statusText.setText(bluetoothAdapter == null
                        ? R.string.status_bluetooth_unavailable
                        : R.string.status_disconnected);
                colorRes = R.color.status_disconnected;
                buttonTextRes = R.string.connect;
                connectButton.setEnabled(bluetoothAdapter != null);
                connectButton.setAlpha(1f);
                setControlsEnabled(false);
                break;
        }

        connectButton.setText(buttonTextRes);
        ViewCompat.setBackgroundTintList(statusDot,
                ColorStateList.valueOf(ContextCompat.getColor(this, colorRes)));
    }

    private void setControlsEnabled(boolean enabled) {
        View[] controls = {forwardButton, backwardButton, leftButton, rightButton, stopButton};
        for (View control : controls) {
            control.setEnabled(enabled);
            control.setAlpha(enabled ? 1f : 0.45f);
        }

        if (!enabled) {
            for (HoldTouchListener listener : holdListeners) {
                listener.reset();
            }
        }
    }

    private final class HoldTouchListener implements View.OnTouchListener {

        private final View button;
        private final char command;
        private boolean holding;

        HoldTouchListener(View button, char command) {
            this.button = button;
            this.command = command;
        }

        @Override
        public boolean onTouch(View view, MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (!holding) {
                        holding = true;
                        button.setPressed(true);
                        button.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        sendCommand(command);
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (holding && !isInside(button, event)) {
                        release();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (holding) {
                        release();
                        button.performClick();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    if (holding) {
                        release();
                    }
                    return true;
                default:
                    return false;
            }
        }

        void reset() {
            holding = false;
            button.setPressed(false);
        }

        private void release() {
            holding = false;
            button.setPressed(false);
            sendStop();
        }
    }

    private final class DeviceAdapter extends ArrayAdapter<BluetoothDevice> {

        private final LayoutInflater inflater;

        DeviceAdapter(List<BluetoothDevice> devices) {
            super(MainActivity.this, 0, devices);
            inflater = LayoutInflater.from(MainActivity.this);
        }

        @NonNull
        @Override
        public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
            View view = convertView;
            if (view == null) {
                view = inflater.inflate(R.layout.item_device, parent, false);
            }

            BluetoothDevice device = getItem(position);
            String name = safeDeviceName(device);
            boolean isCar = BluetoothController.DEVICE_NAME.equals(name);

            TextView nameView = view.findViewById(R.id.deviceName);
            TextView addressView = view.findViewById(R.id.deviceAddress);

            nameView.setText(isCar
                    ? getString(R.string.device_name_highlight, name)
                    : name);
            nameView.setTypeface(null, isCar ? Typeface.BOLD : Typeface.NORMAL);
            nameView.setTextColor(ContextCompat.getColor(MainActivity.this,
                    isCar ? R.color.accent : R.color.text_primary));
            addressView.setText(safeDeviceAddress(device));

            return view;
        }
    }
}
