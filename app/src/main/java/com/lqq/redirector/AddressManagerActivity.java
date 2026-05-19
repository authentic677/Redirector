package com.lqq.redirector;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.divider.MaterialDividerItemDecoration;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class AddressManagerActivity extends AppCompatActivity {

    private static final String TAG = "LQQ-redirector";
    private static final int TYPE_HEADER = 0;
    private static final int TYPE_ROW = 1;
    private static final int TYPE_FOOTER = 2;

    private SharedPreferences prefs;
    private List<JSONObject> addressList;
    private AddressAdapter adapter;
    private int evenRowBg = 0x00FFFFFF;
    private int oddRowBg = 0x08F5F5F5;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_address_manager);

        prefs = getSharedPreferences("app_states", MODE_PRIVATE);

        findViewById(R.id.toolbar).setOnClickListener(v -> finish());

        RecyclerView rv = findViewById(R.id.address_list);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new AddressAdapter();
        rv.setAdapter(adapter);
        rv.addItemDecoration(new MaterialDividerItemDecoration(
                this, LinearLayoutManager.VERTICAL));

        reloadList();
    }

    private void reloadList() {
        addressList = loadAddressList();
        adapter.notifyDataSetChanged();
    }

    private List<JSONObject> loadAddressList() {
        try {
            String json = prefs.getString("address_data", "[]");
            JSONArray arr = new JSONArray(json);
            List<JSONObject> result = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                result.add(arr.getJSONObject(i));
            }
            return result;
        } catch (JSONException e) {
            Log.e(TAG, "loadAddressList error", e);
            return new ArrayList<>();
        }
    }

    private void saveAddressList() {
        JSONArray arr = new JSONArray();
        for (JSONObject obj : addressList) {
            arr.put(obj);
        }
        prefs.edit().putString("address_data", arr.toString()).apply();
    }

    private static String getAddress(JSONObject obj) {
        return obj.optString("addr", "");
    }

    private static String getRemark(JSONObject obj) {
        return obj.optString("remark", "");
    }

    private int nextUnnamedIndex() {
        int max = 0;
        for (JSONObject obj : addressList) {
            String remark = getRemark(obj);
            if (remark != null && remark.startsWith("\u672A\u547D\u540D")) {
                try {
                    int n = Integer.parseInt(remark.substring(3));
                    if (n > max) max = n;
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return max + 1;
    }

    private void showAddDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int p = dp(20);
        layout.setPadding(p, dp(12), p, dp(8));

        EditText addrInput = new EditText(this);
        addrInput.setHint("IP:Port");
        layout.addView(addrInput);

        View sp = new View(this);
        sp.setLayoutParams(new LinearLayout.LayoutParams(1, dp(8)));
        layout.addView(sp);

        EditText remarkInput = new EditText(this);
        remarkInput.setHint("Remark (optional, auto if empty)");
        layout.addView(remarkInput);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.add_address_title)
                .setView(layout)
                .setPositiveButton(R.string.add, (dialog, which) -> {
                    String addr = addrInput.getText().toString().trim();
                    if (addr.isEmpty()) {
                        Toast.makeText(this, "Address cannot be empty", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String remark = remarkInput.getText().toString().trim();
                    if (remark.isEmpty()) {
                        remark = "\u672A\u547D\u540D" + nextUnnamedIndex();
                    }
                    for (JSONObject obj : addressList) {
                        if (getAddress(obj).equals(addr)) {
                            Toast.makeText(this, "Address already exists", Toast.LENGTH_SHORT).show();
                            return;
                        }
                    }
                    JSONObject obj = new JSONObject();
                    try {
                        obj.put("addr", addr);
                        obj.put("remark", remark);
                    } catch (JSONException e) {
                        Log.e(TAG, "JSON error", e);
                    }
                    int pos = addressList.size();
                    addressList.add(obj);
                    saveAddressList();
                    prefs.edit().putBoolean("need_redsocks_restart", true).apply();
                    adapter.notifyItemInserted(pos + 1);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showEditDialog(int position) {
        JSONObject obj = addressList.get(position);
        String currentAddr = getAddress(obj);
        String currentRemark = getRemark(obj);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int p = dp(20);
        layout.setPadding(p, dp(12), p, dp(8));

        EditText addrInput = new EditText(this);
        addrInput.setText(currentAddr);
        addrInput.setHint("IP:Port");
        layout.addView(addrInput);

        View sp = new View(this);
        sp.setLayoutParams(new LinearLayout.LayoutParams(1, dp(8)));
        layout.addView(sp);

        EditText remarkInput = new EditText(this);
        remarkInput.setText(currentRemark);
        remarkInput.setHint("Remark");
        layout.addView(remarkInput);

        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.edit_remark_title, currentAddr))
                .setView(layout)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String newAddr = addrInput.getText().toString().trim();
                    if (newAddr.isEmpty()) {
                        Toast.makeText(this, "Address cannot be empty", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String newRemark = remarkInput.getText().toString().trim();

                    for (int i = 0; i < addressList.size(); i++) {
                        if (i != position && getAddress(addressList.get(i)).equals(newAddr)) {
                            Toast.makeText(this, "Address already exists", Toast.LENGTH_SHORT).show();
                            return;
                        }
                    }

                    boolean addrChanged = !newAddr.equals(currentAddr);

                    if (addrChanged) {
                        JSONObject appRules = loadAppRules();
                        JSONObject updated = new JSONObject();
                        Iterator<String> keys = appRules.keys();
                        while (keys.hasNext()) {
                            String pkg = keys.next();
                            try {
                                String val = appRules.getString(pkg);
                                if (val.equals(currentAddr)) {
                                    updated.put(pkg, newAddr);
                                } else {
                                    updated.put(pkg, val);
                                }
                            } catch (JSONException ignored) {
                            }
                        }
                        prefs.edit().putString("app_rules", updated.toString()).apply();
                    }

                    try {
                        obj.put("addr", newAddr);
                        obj.put("remark", newRemark);
                        addressList.set(position, obj);
                        saveAddressList();
                        prefs.edit().putBoolean("need_redsocks_restart", true).apply();
                    } catch (JSONException e) {
                        Log.e(TAG, "JSON error", e);
                    }

                    reloadList();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void confirmDelete(int position) {
        JSONObject obj = addressList.get(position);
        String addr = getAddress(obj);

        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.delete_title, addr))
                .setPositiveButton(android.R.string.yes, (dialog, which) -> {
                    addressList.remove(position);
                    saveAddressList();
                    prefs.edit().putBoolean("need_redsocks_restart", true).apply();
                    adapter.notifyItemRemoved(position + 1);

                    JSONObject appRules = loadAppRules();
                    JSONObject updated = new JSONObject();
                    Iterator<String> keys = appRules.keys();
                    while (keys.hasNext()) {
                        String pkg = keys.next();
                        try {
                            String val = appRules.getString(pkg);
                            if (!val.equals(addr)) {
                                updated.put(pkg, val);
                            }
                        } catch (JSONException ignored) {
                        }
                    }
                    prefs.edit().putString("app_rules", updated.toString()).apply();

                    reloadList();
                })
                .setNegativeButton(android.R.string.no, null)
                .show();
    }

    private JSONObject loadAppRules() {
        try {
            String json = prefs.getString("app_rules", "{}");
            return new JSONObject(json);
        } catch (JSONException e) {
            Log.e(TAG, "loadAppRules error", e);
            return new JSONObject();
        }
    }

    private int dp(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density + 0.5f);
    }

    // --- Adapter ---

    private class AddressAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        @Override
        public int getItemViewType(int position) {
            if (position == 0) return TYPE_HEADER;
            int last = addressList.size() + 1;
            if (position == last) return TYPE_FOOTER;
            return TYPE_ROW;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            if (viewType == TYPE_HEADER) {
                return new HeaderHolder(inflater.inflate(R.layout.item_address_header, parent, false));
            }
            if (viewType == TYPE_FOOTER) {
                return new FooterHolder(inflater.inflate(R.layout.item_address_footer, parent, false));
            }
            return new RowHolder(inflater.inflate(R.layout.item_address, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (holder instanceof HeaderHolder) return;
            if (holder instanceof FooterHolder) {
                ((FooterHolder) holder).btnAdd.setOnClickListener(v -> showAddDialog());
                return;
            }
            RowHolder h = (RowHolder) holder;
            int dataPos = position - 1;
            JSONObject obj = addressList.get(dataPos);
            String addr = getAddress(obj);
            String remark = getRemark(obj);

            h.tvAddress.setText(addr);

            if (!remark.isEmpty()) {
                h.tvRemark.setVisibility(View.VISIBLE);
                h.tvRemark.setText(remark);
            } else {
                h.tvRemark.setVisibility(View.GONE);
            }

            h.rowRoot.setBackgroundColor(dataPos % 2 == 0 ? evenRowBg : oddRowBg);

            h.btnEdit.setOnClickListener(v -> showEditDialog(dataPos));
            h.btnDelete.setOnClickListener(v -> confirmDelete(dataPos));
        }

        @Override
        public int getItemCount() {
            return addressList.size() + 2;
        }

        class HeaderHolder extends RecyclerView.ViewHolder {
            HeaderHolder(View v) {
                super(v);
            }
        }

        class FooterHolder extends RecyclerView.ViewHolder {
            final View btnAdd;

            FooterHolder(View v) {
                super(v);
                btnAdd = v.findViewById(R.id.btn_add_row);
            }
        }

        class RowHolder extends RecyclerView.ViewHolder {
            final View rowRoot;
            final TextView tvAddress;
            final TextView tvRemark;
            final ImageButton btnEdit;
            final ImageButton btnDelete;

            RowHolder(View v) {
                super(v);
                rowRoot = v.findViewById(R.id.row_root);
                tvAddress = v.findViewById(R.id.tv_address);
                tvRemark = v.findViewById(R.id.tv_remark);
                btnEdit = v.findViewById(R.id.btn_edit);
                btnDelete = v.findViewById(R.id.btn_delete);
            }
        }
    }
}
