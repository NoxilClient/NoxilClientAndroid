package git.artdeell.mojo;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

public final class NoxilDefaults {
    public static final String SERVER_ADDRESS = "";
    public static final int SERVER_PORT = 25565;
    public static final String MOD_ASSET = "noxilclient.jar";
    public static final String MOD_FILE_NAME = "noxilclient.jar";

    private NoxilDefaults() {}

    public static void addServerArgs(List<String> args) {
        if (args == null || SERVER_ADDRESS.isEmpty()) return;
        if (args.contains("--server") || args.contains("--quickPlayMultiplayer")) return;
        args.add("--server");
        args.add(SERVER_ADDRESS);
        args.add("--port");
        args.add(String.valueOf(SERVER_PORT));
    }

    public static void installMod(Context context, File gameDir) {
        File modsDir = new File(gameDir, "mods");
        try {
            if (!modsDir.isDirectory() && !modsDir.mkdirs()) {
                Log.w("NoxilDefaults", "Could not create mods directory: " + modsDir);
                return;
            }
        } catch (Throwable e) {
            Log.w("NoxilDefaults", "Could not create mods directory", e);
            return;
        }
        File target = new File(modsDir, MOD_FILE_NAME);
        try (InputStream in = context.getAssets().open(MOD_ASSET);
             FileOutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
        } catch (Throwable e) {
            Log.w("NoxilDefaults", "Could not install Noxil mod", e);
        }
    }
}
