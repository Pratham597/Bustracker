package com.example.busstalker;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import android.Manifest;


import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.google.android.gms.common.api.ResolvableApiException;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.LocationSettingsRequest;
import com.google.android.gms.location.LocationSettingsResponse;
import com.google.android.gms.location.SettingsClient;
import com.google.android.gms.tasks.Task;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.Objects;

public class SelectBusActivity extends AppCompatActivity {

    private static final int LOCATION_PERMISSION_REQUEST = 1001;
    private static final int REQUEST_CHECK_SETTINGS = 2002;
    private boolean isTracking = false;
    private AutoCompleteTextView spinnerBus;
    private MaterialButton btnStart, btnStop;
    private TextView tvGpsStatus;
    private ImageView ivGpsStatus;

    private String selectedBus = null;

    // Firebase
    private FirebaseDatabase database;
    private  DatabaseReference busRef;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_select_bus);

        initViews();
        initFirebase();
        setupBusDropdown();
        setupButtons();
    }

    private void initViews() {
        spinnerBus = findViewById(R.id.spinnerBus);
        btnStart = findViewById(R.id.btnStart);
        btnStop = findViewById(R.id.btnStop);
        tvGpsStatus = findViewById(R.id.tvGpsStatus);
        ivGpsStatus = findViewById(R.id.ivGpsStatus);
    }

    private void initFirebase() {
        database = FirebaseDatabase.getInstance(
                Objects.requireNonNull(System.getenv("APP_DB_URL"))
        );
        busRef = database.getReference("buses");
    }

    private void setupBusDropdown() {
        // Example bus routes – replace with Firebase later if needed
        String[] buses = {
                "BUS-1",
                "BUS-2",
                "BUS-3",
                "BUS-4"
        };

        ArrayAdapter<String> adapter =
                new ArrayAdapter<>(this,
                        android.R.layout.simple_dropdown_item_1line,
                        buses);

        spinnerBus.setAdapter(adapter);

        spinnerBus.setOnItemClickListener((parent, view, position, id) -> {
            selectedBus = buses[position];
        });
    }
    private boolean hasLocationPermission() {
        return ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED;
    }
    private void requestLocationPermission() {
        ActivityCompat.requestPermissions(
                this,
                new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                LOCATION_PERMISSION_REQUEST
        );
    }
    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            @NonNull String[] permissions,
            @NonNull int[] grantResults) {

        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == LOCATION_PERMISSION_REQUEST) {
            if (grantResults.length > 0 &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED) {

                checkGPSSettingsAndStart();
            } else {
                Toast.makeText(
                        this,
                        "Location permission is required to start ride",
                        Toast.LENGTH_LONG
                ).show();
            }
        }
    }

    private void setupButtons() {
        btnStart.setOnClickListener(v -> {
            if (selectedBus == null) {
                Toast.makeText(this, "Please select a bus no.", Toast.LENGTH_SHORT).show();
                return;
            }
            DatabaseReference busStatusRef = database.getReference("buses").child(selectedBus).child("status");

            busStatusRef.get().addOnCompleteListener(task -> {
                if (task.isSuccessful()) {
                    Boolean status = task.getResult().getValue(Boolean.class);
                    assert status != null;
                    if (status) {
                        Toast.makeText(this, "This bus is already being driven by another driver!", Toast.LENGTH_LONG).show();
                    } else {
                        if (!hasLocationPermission()) {
                            requestLocationPermission();
                        }
                        else {
                            checkGPSSettingsAndStart();
                        }
                    }
                } else {
                    Toast.makeText(this, "Database error. Try again.", Toast.LENGTH_SHORT).show();
                }
            });
        });

        btnStop.setOnClickListener(v -> stopTracking());
    }
    private void checkGPSSettingsAndStart() {
        // Create a high accuracy location request
        LocationRequest locationRequest = LocationRequest.create()
                .setPriority(LocationRequest.PRIORITY_HIGH_ACCURACY);

        LocationSettingsRequest.Builder builder = new LocationSettingsRequest.Builder()
                .addLocationRequest(locationRequest);

        SettingsClient client = LocationServices.getSettingsClient(this);
        Task<LocationSettingsResponse> task = client.checkLocationSettings(builder.build());

        task.addOnSuccessListener(this, locationSettingsResponse -> {
            startTracking();
        });

        task.addOnFailureListener(this, e -> {
            if (e instanceof ResolvableApiException) {
                try {
                    ResolvableApiException resolvable = (ResolvableApiException) e;
                    resolvable.startResolutionForResult(SelectBusActivity.this, REQUEST_CHECK_SETTINGS);
                } catch (Exception sendEx) {
                    Log.e("GPS", "Error showing settings dialog", sendEx);
                }
            }
        });
    }
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CHECK_SETTINGS) {
            if (resultCode == RESULT_OK) {
                startTracking();
            } else {
                Toast.makeText(this, "GPS must be ON to track the bus.", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void startTracking() {
        if(isTracking) return;
        updateGpsUI(true);
        isTracking=true;
        database.getReference("buses").child(selectedBus).child("status").setValue(Boolean.TRUE);
        Intent serviceIntent = new Intent(this, LocationService.class);

        serviceIntent.putExtra("BUS_ID", selectedBus);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }


        btnStart.setEnabled(false);
        btnStop.setEnabled(true);
        spinnerBus.setEnabled(false);

        Toast.makeText(this, "Ride started for " + selectedBus, Toast.LENGTH_SHORT).show();
    }

    private void stopTracking() {
        database.getReference("buses").child(selectedBus).child("status").setValue(Boolean.FALSE);
        stopService(new Intent(this, LocationService.class));

        updateGpsUI(false);
        isTracking = false;
        btnStart.setEnabled(true);
        btnStop.setEnabled(false);
        spinnerBus.setEnabled(true);

        Toast.makeText(this, "Ride stopped", Toast.LENGTH_SHORT).show();

    }

    private void updateGpsUI(boolean active) {
        if (active) {
            tvGpsStatus.setText("Connected");
            tvGpsStatus.setTextColor(Color.parseColor("#4CAF50"));
            ivGpsStatus.setColorFilter(Color.parseColor("#4CAF50"));
        } else {
            tvGpsStatus.setText("Disconnected");
            tvGpsStatus.setTextColor(Color.parseColor("#F44336"));
            ivGpsStatus.setColorFilter(Color.parseColor("#F44336"));
        }
    }

    // Handle Logout
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_logout) {

            FirebaseAuth.getInstance().signOut();

            Intent intent = new Intent(SelectBusActivity.this, LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}

