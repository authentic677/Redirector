package com.lqq.redirector;

import android.graphics.drawable.Drawable;

public class AppInfo {
    private final Drawable icon;
    private final String appName;
    private final String packageName;
    private final String version;
    private final int uid;

    public AppInfo(Drawable icon, String appName, String packageName, String version, int uid) {
        this.icon = icon;
        this.appName = appName;
        this.packageName = packageName;
        this.version = version;
        this.uid = uid;
    }

    public Drawable getIcon() { return icon; }
    public String getAppName() { return appName; }
    public String getPackageName() { return packageName; }
    public String getVersion() { return version; }
    public int getUid() { return uid; }
}
