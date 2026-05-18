package com.lqq.redirector;

import androidx.appcompat.app.AppCompatActivity;

import android.os.Bundle;
import android.widget.TextView;

import com.lqq.redirector.databinding.ActivityMainBinding;

public class MainActivity extends AppCompatActivity {

    // Used to load the 'redirector' library on application startup.
    static {
        System.loadLibrary("redirector");
    }

    private ActivityMainBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Example of a call to a native method
        TextView tv = binding.sampleText;
        tv.setText(stringFromJNI());
    }

    /**
     * A native method that is implemented by the 'redirector' native library,
     * which is packaged with this application.
     */
    public native String stringFromJNI();
}