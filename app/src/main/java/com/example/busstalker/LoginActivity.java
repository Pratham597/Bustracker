package com.example.busstalker;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import androidx.core.splashscreen.SplashScreen;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.PhoneAuthCredential;
import com.google.firebase.auth.PhoneAuthOptions;
import com.google.firebase.auth.PhoneAuthProvider;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.Objects;
import java.util.concurrent.TimeUnit;

public class LoginActivity extends AppCompatActivity {

    private TextInputEditText etMobileNumber, etOTP;
    private TextInputLayout otpInputLayout;
    private MaterialButton btnAction;
    private TextView tvResendOtp;

    private FirebaseAuth mAuth;
    private DatabaseReference driverRef;

    private String verificationId;
    private PhoneAuthProvider.ForceResendingToken resendToken;

    private boolean isOtpSent = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen splashScreen = SplashScreen.installSplashScreen(this);
        final boolean[] isCheckingAuth = { true };

        splashScreen.setKeepOnScreenCondition(() -> isCheckingAuth[0]);
        super.onCreate(savedInstanceState);
        mAuth = FirebaseAuth.getInstance();

        FirebaseDatabase database = FirebaseDatabase.getInstance(Objects.requireNonNull(System.getenv("APP_DB_URL")));
        if (mAuth.getCurrentUser() != null) {
            startActivity(new Intent(this, SelectBusActivity.class));
            finish();

            isCheckingAuth[0] = false;
            return;
        }

        setContentView(R.layout.activity_login);
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            isCheckingAuth[0] = false;
        }, 500);
        driverRef = database.getReference("drivers");

        // Views
        etMobileNumber = findViewById(R.id.etMobileNumber);
        etOTP = findViewById(R.id.etOTP);
        otpInputLayout = findViewById(R.id.otpInputLayout);
        btnAction = findViewById(R.id.btnAction);
        tvResendOtp = findViewById(R.id.tvResendOtp);

        btnAction.setOnClickListener(v -> {
            btnAction.setEnabled(false);
            if (!isOtpSent) {
                checkDriverAndSendOtp();
            } else {
                verifyOtp();
            }
        });

        tvResendOtp.setOnClickListener(v -> resendOtp());
    }

    /* ---------------- STEP 1: CHECK DRIVER ---------------- */

    private void checkDriverAndSendOtp() {
        String mobile = Objects.requireNonNull(etMobileNumber.getText()).toString().trim();

        if (mobile.length() != 10) {
            etMobileNumber.setError("Enter valid mobile number");
            return;
        }

        driverRef.orderByChild("phone")
                .equalTo(mobile)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (snapshot.exists()) {
                            sendOtp("+91" + mobile);
                        } else {
                            btnAction.setEnabled(true);
                            Toast.makeText(LoginActivity.this,
                                    "Driver not registered",
                                    Toast.LENGTH_LONG).show();
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        btnAction.setEnabled(true);
                        Toast.makeText(LoginActivity.this,
                                "Database error",
                                Toast.LENGTH_SHORT).show();
                    }
                });

    }

    /* ---------------- STEP 2: SEND OTP ---------------- */

    private void sendOtp(String phoneNumber) {
        PhoneAuthOptions options =
                PhoneAuthOptions.newBuilder(mAuth)
                        .setPhoneNumber(phoneNumber)
                        .setTimeout(60L, TimeUnit.SECONDS)
                        .setActivity(this)
                        .setCallbacks(callbacks)
                        .build();

        PhoneAuthProvider.verifyPhoneNumber(options);
    }

    PhoneAuthProvider.OnVerificationStateChangedCallbacks callbacks =
            new PhoneAuthProvider.OnVerificationStateChangedCallbacks() {

                @Override
                public void onVerificationCompleted(@NonNull PhoneAuthCredential credential) {
                    signInWithCredential(credential);
                }

                @Override
                public void onVerificationFailed(@NonNull FirebaseException e) {
                    Toast.makeText(LoginActivity.this,
                            e.getMessage(),
                            Toast.LENGTH_LONG).show();
                }

                @SuppressLint("SetTextI18n")
                @Override
                public void onCodeSent(@NonNull String verId,
                                       @NonNull PhoneAuthProvider.ForceResendingToken token) {

                    verificationId = verId;
                    resendToken = token;

                    isOtpSent = true;
                    otpInputLayout.setVisibility(View.VISIBLE);
                    tvResendOtp.setVisibility(View.VISIBLE);
                    btnAction.setEnabled(true);
                    btnAction.setText("VERIFY OTP");


                    Toast.makeText(LoginActivity.this,
                            "OTP Sent",
                            Toast.LENGTH_SHORT).show();
                }
            };

    /* ---------------- STEP 3: VERIFY OTP ---------------- */

    private void verifyOtp() {
        String otp = Objects.requireNonNull(etOTP.getText()).toString().trim();

        if (otp.length() < 6) {
            btnAction.setEnabled(true);
            etOTP.setError("Invalid OTP");

            return;
        }

        PhoneAuthCredential credential =
                PhoneAuthProvider.getCredential(verificationId, otp);

        signInWithCredential(credential);
    }

    private void signInWithCredential(PhoneAuthCredential credential) {
        mAuth.signInWithCredential(credential)
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {

                        Toast.makeText(this,
                                "Login Successful",
                                Toast.LENGTH_SHORT).show();

                        startActivity(new Intent(this, SelectBusActivity.class));
                        finish();

                    } else {
                        btnAction.setEnabled(true);
                        Toast.makeText(this,
                                "OTP Verification Failed",
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    /* ---------------- RESEND OTP ---------------- */

    private void resendOtp() {
        String mobile = Objects.requireNonNull(etMobileNumber.getText()).toString().trim();

        PhoneAuthOptions options =
                PhoneAuthOptions.newBuilder(mAuth)
                        .setPhoneNumber("+91" + mobile)
                        .setTimeout(60L, TimeUnit.SECONDS)
                        .setActivity(this)
                        .setForceResendingToken(resendToken)
                        .setCallbacks(callbacks)
                        .build();

        PhoneAuthProvider.verifyPhoneNumber(options);
    }
}
