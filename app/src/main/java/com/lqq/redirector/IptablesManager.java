package com.lqq.redirector;

import android.util.Log;

public class IptablesManager {

    private static final String TAG = "LQQ-redirector";

    static {
        System.loadLibrary("redirector");
    }

    private static native boolean nativeExecute(String command);

    private static native String nativeExecuteForOutput(String command);

    public static boolean addRule(int uid, String destination) {
        String cmd = "iptables -t nat -A OUTPUT -p tcp -m owner --uid-owner " + uid
                + " ! -d 127.0.0.1/32 -j DNAT --to-destination " + destination;
        Log.d(TAG, "addRule uid=" + uid + " dest=" + destination);
        boolean ok = nativeExecute(cmd);
        Log.d(TAG, "addRule result=" + ok);
        return ok;
    }

    public static boolean removeRule(int uid, String destination) {
        String cmd = "iptables -t nat -D OUTPUT -p tcp -m owner --uid-owner " + uid
                + " ! -d 127.0.0.1/32 -j DNAT --to-destination " + destination;
        Log.d(TAG, "removeRule uid=" + uid + " dest=" + destination);
        boolean ok = nativeExecute(cmd);
        Log.d(TAG, "removeRule result=" + ok);
        return ok;
    }

    public static void clearRulesForAddress(String address) {
        String cmd = "iptables -t nat -L OUTPUT -n --line-numbers 2>/dev/null" +
                " | grep -F \"to:" + address + "\"" +
                " | awk '{print $1}'" +
                " | sort -rn" +
                " | while read num; do iptables -t nat -D OUTPUT $num 2>/dev/null; done";
        Log.d(TAG, "clearRulesForAddress " + address);
        nativeExecute(cmd);
    }

    public static boolean execute(String command) {
        Log.d(TAG, "execute: " + command);
        return nativeExecute(command);
    }

    public static void clearAllLocalhostRules() {
        String cmd = "iptables -t nat -L OUTPUT -n --line-numbers 2>/dev/null" +
                " | grep -F \"to:127.0.0.1:\"" +
                " | awk '{print $1}'" +
                " | sort -rn" +
                " | while read num; do iptables -t nat -D OUTPUT $num 2>/dev/null; done";
        Log.d(TAG, "clearAllLocalhostRules");
        nativeExecute(cmd);
    }

    public static String executeForOutput(String command) {
        Log.d(TAG, "executeForOutput: " + command);
        return nativeExecuteForOutput(command);
    }
}
