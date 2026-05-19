package com.lqq.redirector;

import android.content.Context;
import android.util.Log;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.util.List;

public class RedsocksManager {

    private static final String TAG = "LQQ-redirector";
    private static final String ASSET_PATH = "redsocks";
    private static final String BIN_NAME = "redsocks";
    private static final String SO_NAME = "libevent_core-2.1.so";
    private static final String CONF_NAME = "redsocks.conf";
    private static final String PID_NAME = "redsocks.pid";
    private static final String PORT_NAME = "redsocks.ports";

    private final String filesDir;
    private final String binPath;
    private final String soPath;
    private final String confPath;
    private final String pidPath;
    private final String portPath;

    private int[] ports;

    public RedsocksManager(Context context) {
        this.filesDir = context.getFilesDir().getAbsolutePath();
        this.binPath = filesDir + "/" + BIN_NAME;
        this.soPath = filesDir + "/" + SO_NAME;
        this.confPath = filesDir + "/" + CONF_NAME;
        this.pidPath = filesDir + "/" + PID_NAME;
        this.portPath = filesDir + "/" + PORT_NAME;
    }

    private boolean extractAsset(Context context, String assetName, String destPath, boolean executable) {
        File dest = new File(destPath);
        if (dest.exists()) {
            Log.d(TAG, "already exists " + destPath);
            return true;
        }
        try {
            InputStream is = context.getAssets().open(ASSET_PATH + "/" + assetName);
            FileOutputStream os = new FileOutputStream(dest);
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) != -1) {
                os.write(buf, 0, n);
            }
            is.close();
            os.close();
            if (executable) {
                dest.setExecutable(true);
            }
            Log.d(TAG, "extracted " + assetName + " to " + destPath + " size=" + dest.length());
            return true;
        } catch (Exception e) {
            Log.e(TAG, "extract " + assetName + " failed", e);
            return false;
        }
    }

    public boolean extractBinary(Context context) {
        boolean binOk = extractAsset(context, BIN_NAME, binPath, true);
        boolean soOk = extractAsset(context, SO_NAME, soPath, false);
        return binOk && soOk;
    }

    public boolean generateConfig(List<JSONObject> addressList) {
        Log.d(TAG, "generateConfig with " + addressList.size() + " addresses");
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("base {\n");
            sb.append("\tlog_debug = off;\n");
            sb.append("\tlog_info = on;\n");
            sb.append("\tlog = stderr;\n");
            sb.append("\tdaemon = on;\n");
            sb.append("\tredirector = iptables;\n");
            sb.append("}\n\n");

            for (JSONObject obj : addressList) {
                String addr = obj.optString("addr", "");
                if (addr.isEmpty()) continue;
                String[] parts = addr.split(":");
                if (parts.length < 2) continue;
                String ip = parts[0];
                String port = parts[1];

                sb.append("redsocks {\n");
                sb.append("\tlocal_ip = 127.0.0.1;\n");
                sb.append("\tip = ").append(ip).append(";\n");
                sb.append("\tport = ").append(port).append(";\n");
                sb.append("\ttype = socks5;\n");
                sb.append("}\n\n");
            }

            OutputStreamWriter writer = new OutputStreamWriter(
                    new FileOutputStream(confPath));
            writer.write(sb.toString());
            writer.close();
            Log.d(TAG, "config written to " + confPath);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "generateConfig failed", e);
            return false;
        }
    }

    public boolean isRunning() {
        try {
            String output = IptablesManager.executeForOutput(
                    "kill -0 $(cat " + pidPath + " 2>/dev/null) 2>&1");
            return output == null || output.isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    public void stop() {
        Log.d(TAG, "stopping redsocks");
        IptablesManager.executeForOutput(
                "kill -TERM $(cat " + pidPath + " 2>/dev/null) 2>/dev/null");
        try { Thread.sleep(200); } catch (InterruptedException ignored) {}
        IptablesManager.executeForOutput("rm -f " + pidPath + " " + portPath);
    }

    public boolean start() {
        Log.d(TAG, "starting redsocks");
        String cmd = "export LD_LIBRARY_PATH=$LD_LIBRARY_PATH:" + filesDir + " && " + binPath + " -c " + confPath + " -p " + pidPath + " -l " + portPath;
        boolean ok = IptablesManager.execute(cmd);
        if (ok) {
            try { Thread.sleep(300); } catch (InterruptedException ignored) {}
            ports = readPorts();
            Log.d(TAG, "redsocks started, ports=" + java.util.Arrays.toString(ports));
        } else {
            Log.e(TAG, "redsocks start failed");
        }
        return ok;
    }

    public boolean restart(List<JSONObject> addressList) {
        Log.d(TAG, "restart redsocks");
        stop();
        if (!generateConfig(addressList)) return false;
        return start();
    }

    public int[] readPorts() {
        try {
            String output = IptablesManager.executeForOutput("cat " + portPath);
            if (output == null || output.trim().isEmpty()) {
                Log.w(TAG, "port file empty or missing");
                return new int[0];
            }
            String[] lines = output.trim().split("\n");
            int[] result = new int[lines.length];
            for (int i = 0; i < lines.length; i++) {
                result[i] = Integer.parseInt(lines[i].trim());
            }
            return result;
        } catch (Exception e) {
            Log.e(TAG, "readPorts failed", e);
            return new int[0];
        }
    }

    public int getPortForAddress(int addressIndex) {
        if (ports != null && addressIndex >= 0 && addressIndex < ports.length) {
            return ports[addressIndex];
        }
        return -1;
    }

    public int[] getPorts() {
        return ports;
    }

    public String getPidPath() {
        return pidPath;
    }

    public String getPortPath() {
        return portPath;
    }
}
