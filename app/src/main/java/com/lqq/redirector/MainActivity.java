package com.lqq.redirector;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.lqq.redirector.databinding.ActivityMainBinding;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.DataOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "LQQ-redirector";

    private ActivityMainBinding binding;
    private AppListAdapter adapter;
    private SharedPreferences prefs;
    private RedsocksManager redsocks;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.d(TAG, "onCreate");

        EdgeToEdge.enable(this);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        prefs = getSharedPreferences("app_states", MODE_PRIVATE);

        redsocks = new RedsocksManager(this);
        redsocks.extractBinary(this);

        migrateIfNeeded();
        initAddresses();

        RecyclerView recyclerView = binding.appList;
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new AppListAdapter();
        recyclerView.setAdapter(adapter);

        loadInstalledApps();

        adapter.setOnAddressClickListener((packageName, uid, currentAddress) -> {
            Log.d(TAG, "addressClick pkg=" + packageName + " uid=" + uid + " current=" + currentAddress);
            showAddressPicker(packageName, uid, currentAddress);
        });

        binding.searchBar.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                adapter.filter(s);
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        binding.btnSettings.setOnClickListener(v ->
                startActivity(new Intent(this, AddressManagerActivity.class)));

        syncAllRules();
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean needRestart = prefs.getBoolean("need_redsocks_restart", false);
        if (needRestart) {
            prefs.edit().remove("need_redsocks_restart").apply();
            Log.d(TAG, "onResume: address list changed, restarting redsocks");
            new Thread(() -> {
                IptablesManager.clearAllLocalhostRules();
                redsocks.restart(loadAddressList());
                reapplyAllRules();
                runOnUiThread(this::refreshAppRules);
            }).start();
        } else {
            refreshAppRules();
        }
    }

    private void migrateIfNeeded() {
        if (prefs.contains("app_rules")) return;

        String activeAddr = prefs.getString("active_address", null);
        if (activeAddr == null) return;

        Log.d(TAG, "migrating old data format to app_rules, active=" + activeAddr);
        JSONObject rules = new JSONObject();

        try {
            String addrJson = prefs.getString("address_data", "[]");
            JSONArray addrArr = new JSONArray(addrJson);
            for (int i = 0; i < addrArr.length(); i++) {
                String addr = addrArr.getJSONObject(i).optString("addr", "");
                if (addr.isEmpty()) continue;
                String oldKey = "rules_" + addr.replace('.', '_').replace(':', '_');
                Set<String> pkgs = prefs.getStringSet(oldKey, null);
                if (pkgs != null) {
                    for (String pkg : pkgs) {
                        rules.put(pkg, addr);
                    }
                }
            }
        } catch (JSONException e) {
            Log.e(TAG, "migration error", e);
        }

        prefs.edit().putString("app_rules", rules.toString()).apply();

        SharedPreferences.Editor editor = prefs.edit();
        Map<String, ?> all = prefs.getAll();
        for (String key : all.keySet()) {
            if (key.startsWith("rules_") || key.equals("active_address")) {
                editor.remove(key);
            }
        }
        editor.apply();
        Log.d(TAG, "migration complete, rules=" + rules.toString());
    }

    private void initAddresses() {
        String json = prefs.getString("address_data", "[]");
        try {
            JSONArray arr = new JSONArray(json);
            if (arr.length() == 0) {
                Log.d(TAG, "initAddresses: no addresses found, using default");
                JSONObject obj = new JSONObject();
                obj.put("addr", "127.0.0.1:16666");
                obj.put("remark", "\u9ED8\u8BA4");
                arr.put(obj);
                prefs.edit().putString("address_data", arr.toString()).apply();
            }
        } catch (JSONException e) {
            Log.e(TAG, "initAddresses error", e);
        }
    }

    private List<JSONObject> loadAddressList() {
        List<JSONObject> list = new ArrayList<>();
        try {
            String json = prefs.getString("address_data", "[]");
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                list.add(arr.getJSONObject(i));
            }
        } catch (JSONException e) {
            Log.e(TAG, "loadAddressList error", e);
        }
        return list;
    }

    private int findAddressIndex(String addr) {
        List<JSONObject> list = loadAddressList();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).optString("addr", "").equals(addr)) {
                return i;
            }
        }
        return -1;
    }

    private String localDestination(String addr) {
        int idx = findAddressIndex(addr);
        if (idx < 0) return addr;
        int port = redsocks.getPortForAddress(idx);
        if (port <= 0) return addr;
        return "127.0.0.1:" + port;
    }

    private List<String> getAddressLabelList() {
        List<String> labels = new ArrayList<>();
        try {
            String json = prefs.getString("address_data", "[]");
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                String addr = obj.optString("addr", "");
                String remark = obj.optString("remark", "");
                if (!remark.isEmpty()) {
                    labels.add(addr + "  (" + remark + ")");
                } else {
                    labels.add(addr);
                }
            }
        } catch (JSONException e) {
            Log.e(TAG, "getAddressLabelList error", e);
        }
        return labels;
    }

    private List<String> getAddressValues() {
        List<String> addrs = new ArrayList<>();
        try {
            String json = prefs.getString("address_data", "[]");
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                addrs.add(arr.getJSONObject(i).optString("addr", ""));
            }
        } catch (JSONException e) {
            Log.e(TAG, "getAddressValues error", e);
        }
        return addrs;
    }

    private void showAddressPicker(String packageName, int uid, String currentAddress) {
        List<String> labels = getAddressLabelList();
        List<String> values = getAddressValues();

        String[] items = new String[labels.size() + 1];
        items[0] = getString(R.string.none);
        for (int i = 0; i < labels.size(); i++) {
            items[i + 1] = labels.get(i);
        }

        int checked = 0;
        for (int i = 0; i < values.size(); i++) {
            if (values.get(i).equals(currentAddress)) {
                checked = i + 1;
                break;
            }
        }

        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.select_address)
                .setSingleChoiceItems(items, checked, (dialog, which) -> {
                    String newAddr = which == 0 ? "" : values.get(which - 1);
                    dialog.dismiss();
                    setAppAddress(packageName, uid, currentAddress, newAddr);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void setAppAddress(String packageName, int uid,
                               String oldAddress, String newAddress) {
        Log.d(TAG, "setAppAddress pkg=" + packageName + " " + oldAddress + " -> " + newAddress);

        if (oldAddress.equals(newAddress)) return;

        String oldDest = oldAddress.isEmpty() ? "" : localDestination(oldAddress);
        String newDest = newAddress.isEmpty() ? "" : localDestination(newAddress);

        boolean oldOk = true;
        if (!oldDest.isEmpty()) {
            oldOk = IptablesManager.removeRule(uid, oldDest);
        }

        boolean newOk = true;
        if (!newDest.isEmpty()) {
            newOk = IptablesManager.addRule(uid, newDest);
        }

        if (oldOk && newOk) {
            JSONObject rules = loadAppRulesJson();
            try {
                if (newAddress.isEmpty()) {
                    rules.remove(packageName);
                } else {
                    rules.put(packageName, newAddress);
                }
            } catch (JSONException e) {
                Log.e(TAG, "JSON error saving app rule", e);
            }
            prefs.edit().putString("app_rules", rules.toString()).apply();
            refreshAppRules();
            Toast.makeText(this,
                    newAddress.isEmpty()
                            ? "Redirect disabled for " + packageName
                            : "Redirect set to " + newAddress,
                    Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Failed to update redirect for " + packageName,
                    Toast.LENGTH_SHORT).show();
            refreshAppRules();
        }
    }

    private JSONObject loadAppRulesJson() {
        try {
            return new JSONObject(prefs.getString("app_rules", "{}"));
        } catch (JSONException e) {
            Log.e(TAG, "loadAppRulesJson error", e);
            return new JSONObject();
        }
    }

    private Map<String, String> loadAppRulesMap() {
        Map<String, String> map = new HashMap<>();
        JSONObject rules = loadAppRulesJson();
        Iterator<String> keys = rules.keys();
        while (keys.hasNext()) {
            String pkg = keys.next();
            try {
                map.put(pkg, rules.getString(pkg));
            } catch (JSONException ignored) {
            }
        }
        return map;
    }

    private void refreshAppRules() {
        adapter.setAppRules(loadAppRulesMap());
        adapter.setAddressRemarks(loadAddressRemarks());
    }

    private Map<String, String> loadAddressRemarks() {
        Map<String, String> map = new HashMap<>();
        try {
            String json = prefs.getString("address_data", "[]");
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                map.put(obj.optString("addr", ""), obj.optString("remark", ""));
            }
        } catch (JSONException e) {
            Log.e(TAG, "loadAddressRemarks error", e);
        }
        return map;
    }

    private void reapplyAllRules() {
        Log.d(TAG, "reapplyAllRules with redsocks ports");
        JSONObject rules = loadAppRulesJson();
        PackageManager pm = getPackageManager();
        int ok = 0, fail = 0;
        Iterator<String> keys = rules.keys();
        while (keys.hasNext()) {
            String pkg = keys.next();
            try {
                String addr = rules.getString(pkg);
                String dest = localDestination(addr);
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                if (IptablesManager.addRule(ai.uid, dest)) {
                    ok++;
                } else {
                    fail++;
                }
            } catch (PackageManager.NameNotFoundException e) {
                Log.w(TAG, "reapply: package not found, cleaning: " + pkg);
                rules.remove(pkg);
            } catch (JSONException e) {
                Log.e(TAG, "reapply error", e);
            }
        }
        prefs.edit().putString("app_rules", rules.toString()).apply();
        Log.d(TAG, "reapplyAllRules done: " + ok + " ok, " + fail + " failed");

        int finalOk = ok;
        int finalFail = fail;
        runOnUiThread(() -> {
            String msg = finalFail > 0
                    ? finalOk + " rules applied, " + finalFail + " failed"
                    : finalOk + " rules applied";
            Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
        });
    }

    private void syncAllRules() {
        new Thread(() -> {
            Log.d(TAG, "syncAllRules: full redsocks restart");
            IptablesManager.clearAllLocalhostRules();
            redsocks.stop();
            redsocks.generateConfig(loadAddressList());
            boolean started = redsocks.start();
            if (started) {
                reapplyAllRules();
            } else {
                Log.e(TAG, "syncAllRules: redsocks start failed");
                runOnUiThread(() -> Toast.makeText(MainActivity.this,
                        "Failed to start redsocks", Toast.LENGTH_LONG).show());
            }
            runOnUiThread(this::refreshAppRules);
        }).start();
    }

    private void loadInstalledApps() {
        PackageManager pm = getPackageManager();
        @SuppressWarnings("deprecation")
        List<PackageInfo> packages = pm.getInstalledPackages(0);
        List<AppInfo> apps = new ArrayList<>();

        for (PackageInfo pkg : packages) {
            if ((pkg.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0) {
                continue;
            }
            AppInfo info = new AppInfo(
                    pkg.applicationInfo.loadIcon(pm),
                    pkg.applicationInfo.loadLabel(pm).toString(),
                    pkg.packageName,
                    pkg.versionName != null ? pkg.versionName : "",
                    pkg.applicationInfo.uid
            );
            apps.add(info);
        }

        Log.d(TAG, "loadInstalledApps: " + apps.size() + " third-party apps");
        adapter.setApps(apps);
        refreshAppRules();
    }
}
