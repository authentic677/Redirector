package com.lqq.redirector;

import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AppListAdapter extends RecyclerView.Adapter<AppListAdapter.ViewHolder> {

    private static final String TAG = "LQQ-redirector";

    private final List<AppInfo> allApps = new ArrayList<>();
    private final List<AppInfo> filteredApps = new ArrayList<>();
    private Map<String, String> appRules = new HashMap<>();
    private Map<String, String> addrRemarks = new HashMap<>();
    private OnAddressClickListener clickListener;

    public interface OnAddressClickListener {
        void onAddressClick(String packageName, int uid, String currentAddress);
    }

    public void setOnAddressClickListener(OnAddressClickListener listener) {
        this.clickListener = listener;
    }

    public void setAppRules(Map<String, String> rules) {
        appRules = new HashMap<>(rules);
        notifyDataSetChanged();
    }

    public void setAddressRemarks(Map<String, String> remarks) {
        addrRemarks = new HashMap<>(remarks);
        notifyDataSetChanged();
    }

    public void setApps(List<AppInfo> apps) {
        allApps.clear();
        allApps.addAll(apps);
        filteredApps.clear();
        filteredApps.addAll(apps);
        Log.d(TAG, "adapter setApps count=" + apps.size());
        notifyDataSetChanged();
    }

    public void filter(CharSequence query) {
        filteredApps.clear();
        if (query == null || query.length() == 0) {
            filteredApps.addAll(allApps);
        } else {
            String q = query.toString().toLowerCase();
            for (AppInfo app : allApps) {
                if (app.getAppName().toLowerCase().contains(q)
                        || app.getPackageName().toLowerCase().contains(q)) {
                    filteredApps.add(app);
                }
            }
        }
        Log.d(TAG, "adapter filter query=" + query + " count=" + filteredApps.size());
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_app, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        AppInfo app = filteredApps.get(position);
        String pkg = app.getPackageName();
        int uid = app.getUid();
        String addr = appRules.get(pkg);

        holder.icon.setImageDrawable(app.getIcon());
        holder.appName.setText(app.getAppName());
        holder.appPackage.setText(pkg);
        holder.appVersion.setText(app.getVersion());
        holder.appUid.setText(String.valueOf(uid));

        if (addr != null && !addr.isEmpty()) {
            holder.tvRedirectAddr.setText(addr);
            holder.tvRedirectAddr.setTextColor(0xFF6200EE);
            holder.tvRedirectAddr.setVisibility(View.VISIBLE);

            String remark = addrRemarks.get(addr);
            if (remark != null && !remark.isEmpty()) {
                holder.tvRedirectRemark.setText(remark);
                holder.tvRedirectRemark.setVisibility(View.VISIBLE);
            } else {
                holder.tvRedirectRemark.setVisibility(View.GONE);
            }
        } else {
            holder.tvRedirectAddr.setText(R.string.redirect_not_set);
            holder.tvRedirectAddr.setTextColor(0xFF9E9E9E);
            holder.tvRedirectAddr.setVisibility(View.VISIBLE);
            holder.tvRedirectRemark.setVisibility(View.GONE);
        }

        holder.redirectContainer.setOnClickListener(v -> {
            if (clickListener != null) {
                clickListener.onAddressClick(pkg, uid, addr != null ? addr : "");
            }
        });
    }

    @Override
    public int getItemCount() {
        return filteredApps.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ImageView icon;
        final TextView appName;
        final TextView appPackage;
        final TextView appVersion;
        final TextView appUid;
        final View redirectContainer;
        final TextView tvRedirectRemark;
        final TextView tvRedirectAddr;

        ViewHolder(View itemView) {
            super(itemView);
            icon = itemView.findViewById(R.id.app_icon);
            appName = itemView.findViewById(R.id.app_name);
            appPackage = itemView.findViewById(R.id.app_package);
            appVersion = itemView.findViewById(R.id.app_version);
            appUid = itemView.findViewById(R.id.app_uid);
            redirectContainer = itemView.findViewById(R.id.redirect_container);
            tvRedirectRemark = itemView.findViewById(R.id.tv_redirect_remark);
            tvRedirectAddr = itemView.findViewById(R.id.tv_redirect_addr);
        }
    }
}
