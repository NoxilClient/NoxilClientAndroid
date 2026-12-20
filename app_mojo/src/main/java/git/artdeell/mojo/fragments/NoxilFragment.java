package git.artdeell.mojo.fragments;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import git.artdeell.mojo.R;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.noxil.NoxilApi;

public class NoxilFragment extends Fragment {
    public static final String TAG = "NoxilFragment";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView accountView;
    private TextView coinsView;
    private TextView codeView;
    private TextView loginStatusView;
    private Button signInButton;
    private Button logoutButton;
    private Button openLinkButton;
    private Button refreshButton;
    private LinearLayout listingsView;

    private String verificationUri = "https://www.microsoft.com/link";
    private String pendingDeviceCode = "";
    private boolean active = true;

    public NoxilFragment() {
        super(R.layout.fragment_noxil);
    }

    /** True only when the fragment is attached and its views are alive. */
    private boolean uiReady() {
        return isAdded()
                && getView() != null
                && accountView != null
                && coinsView != null
                && codeView != null
                && loginStatusView != null
                && signInButton != null
                && logoutButton != null
                && openLinkButton != null
                && refreshButton != null
                && listingsView != null;
    }

    private void toast(String text, int duration) {
        if (!uiReady()) return;
        try {
            Toast.makeText(getContext(), text, duration).show();
        } catch (Throwable ignored) {
        }
    }

    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            if (!active || !isAdded()) return;
            final String code = pendingDeviceCode;
            if (code.isEmpty()) return;
            new Thread(() -> {
                try {
                    final JSONObject data = NoxilApi.pollDeviceLogin(code);
                    final Context context = getContext();
                    final android.app.Activity activity = getActivity();
                    if (!isAdded() || context == null || activity == null) return;
                    activity.runOnUiThread(() -> handlePoll(data, code));
                } catch (final Exception e) {
                    final android.app.Activity activity = getActivity();
                    if (!isAdded() || activity == null) return;
                    activity.runOnUiThread(() -> {
                        if (!active || !uiReady()) return;
                        loginStatusView.setText(getString(R.string.noxil_login_error, String.valueOf(e.getMessage())));
                        schedulePoll(code, 5000);
                    });
                }
            }).start();
        }
    };

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        accountView = view.findViewById(R.id.noxil_account);
        coinsView = view.findViewById(R.id.noxil_coins);
        codeView = view.findViewById(R.id.noxil_code);
        loginStatusView = view.findViewById(R.id.noxil_login_status);
        signInButton = view.findViewById(R.id.noxil_signin);
        logoutButton = view.findViewById(R.id.noxil_logout);
        openLinkButton = view.findViewById(R.id.noxil_open_link);
        refreshButton = view.findViewById(R.id.noxil_refresh);
        listingsView = view.findViewById(R.id.noxil_listings);

        if (!uiReady()) return;
        signInButton.setOnClickListener(v -> startLogin());
        logoutButton.setOnClickListener(v -> signOut());
        openLinkButton.setOnClickListener(v -> Tools.openURL(requireActivity(), verificationUri));
        refreshButton.setOnClickListener(v -> loadState());

        renderAccount();
    }

    @Override
    public void onResume() {
        super.onResume();
        active = true;
        try {
            renderAccount();
            Context context = getContext();
            if (context != null && NoxilApi.isSignedIn(context)) loadState();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onPause() {
        active = false;
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        active = false;
        handler.removeCallbacks(pollTask);
        pendingDeviceCode = "";
        accountView = null;
        coinsView = null;
        codeView = null;
        loginStatusView = null;
        signInButton = null;
        logoutButton = null;
        openLinkButton = null;
        refreshButton = null;
        listingsView = null;
        super.onDestroyView();
    }

    private void renderAccount() {
        if (!uiReady()) return;
        Context context = getContext();
        if (context == null) return;
        boolean signedIn = NoxilApi.isSignedIn(context);
        if (signedIn) {
            accountView.setText(getString(R.string.noxil_signed_in_as, NoxilApi.getUsername(context)));
            coinsView.setText(getString(R.string.noxil_coins_format, NoxilApi.getCoins(context)));
            signInButton.setVisibility(View.GONE);
            logoutButton.setVisibility(View.VISIBLE);
        } else {
            accountView.setText(R.string.noxil_not_signed_in);
            coinsView.setText("");
            signInButton.setEnabled(true);
            signInButton.setVisibility(View.VISIBLE);
            logoutButton.setVisibility(View.GONE);
            codeView.setVisibility(View.GONE);
            openLinkButton.setVisibility(View.GONE);
            loginStatusView.setText("");
            listingsView.removeAllViews();
        }
    }

    private void startLogin() {
        if (!uiReady()) return;
        signInButton.setEnabled(false);
        loginStatusView.setText(R.string.noxil_contacting_microsoft);
        new Thread(() -> {
            try {
                final JSONObject data = NoxilApi.startDeviceLogin();
                final android.app.Activity activity = getActivity();
                if (!isAdded() || activity == null) return;
                activity.runOnUiThread(() -> handleStart(data));
            } catch (final Exception e) {
                final android.app.Activity activity = getActivity();
                if (!isAdded() || activity == null) return;
                activity.runOnUiThread(() -> {
                    if (!uiReady()) return;
                    signInButton.setEnabled(true);
                    loginStatusView.setText(getString(R.string.noxil_login_error, String.valueOf(e.getMessage())));
                });
            }
        }).start();
    }

    private void handleStart(JSONObject data) {
        if (!uiReady()) return;
        signInButton.setEnabled(true);
        if (data == null || !data.optBoolean("ok")) {
            loginStatusView.setText(getString(R.string.noxil_login_error, data == null ? "No response" : data.optString("error", "Login failed")));
            return;
        }
        String userCode = data.optString("userCode", "");
        verificationUri = data.optString("verificationUri", "https://www.microsoft.com/link");
        codeView.setText(formatCode(userCode));
        codeView.setVisibility(View.VISIBLE);
        openLinkButton.setVisibility(View.VISIBLE);
        loginStatusView.setText(R.string.noxil_waiting_sign_in);
        int interval = data.optInt("interval", 5);
        schedulePoll(data.optString("deviceCode", ""), interval * 1000L);
    }

    private static String formatCode(String code) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < code.length(); i++) {
            if (i > 0 && i % 4 == 0) sb.append(' ');
            sb.append(code.charAt(i));
        }
        return sb.toString();
    }

    private void schedulePoll(String deviceCode, long delay) {
        pendingDeviceCode = deviceCode;
        handler.removeCallbacks(pollTask);
        handler.postDelayed(pollTask, Math.max(3000, delay));
    }

    private void handlePoll(JSONObject data, String code) {
        if (!active || !uiReady()) return;
        Context context = getContext();
        if (context == null) return;
        JSONObject profile = data == null ? null : data.optJSONObject("profile");
        if (data != null && data.optBoolean("ok") && profile != null) {
            pendingDeviceCode = "";
            handler.removeCallbacks(pollTask);
            String uuid = profile.optString("uuid", "");
            String username = profile.optString("username", "Player");
            String skinUrl = profile.optString("skinUrl", "");
            NoxilApi.saveAccount(context, uuid, username, skinUrl);
            new Thread(() -> NoxilApi.rememberUser(uuid, username)).start();
            codeView.setVisibility(View.GONE);
            openLinkButton.setVisibility(View.GONE);
            loginStatusView.setText(getString(R.string.noxil_welcome, NoxilApi.getUsername(context)));
            toast(getString(R.string.noxil_welcome, NoxilApi.getUsername(context)), Toast.LENGTH_SHORT);
            renderAccount();
            loadState();
            return;
        }
        if (data != null && data.optBoolean("pending")) {
            schedulePoll(code, 5000);
            return;
        }
        pendingDeviceCode = "";
        loginStatusView.setText(getString(R.string.noxil_login_error, data == null ? "No response" : data.optString("error", "Login failed")));
    }

    private void signOut() {
        if (!uiReady()) return;
        Context context = getContext();
        if (context == null) return;
        pendingDeviceCode = "";
        handler.removeCallbacks(pollTask);
        NoxilApi.clearAccount(context);
        renderAccount();
        toast(getString(R.string.noxil_signed_out), Toast.LENGTH_SHORT);
    }

    private void loadState() {
        if (!uiReady()) return;
        Context context = getContext();
        if (context == null || !NoxilApi.isSignedIn(context)) return;
        final String uuid = NoxilApi.getUuid(context);
        coinsView.setText(R.string.noxil_loading);
        new Thread(() -> {
            try {
                final JSONObject data = NoxilApi.fetchState(uuid);
                final android.app.Activity activity = getActivity();
                if (!isAdded() || activity == null) return;
                activity.runOnUiThread(() -> applyState(data));
            } catch (final Exception e) {
                final android.app.Activity activity = getActivity();
                if (!isAdded() || activity == null) return;
                activity.runOnUiThread(() -> {
                    if (!uiReady()) return;
                    renderAccount();
                    if (active) toast(getString(R.string.noxil_login_error, String.valueOf(e.getMessage())), Toast.LENGTH_SHORT);
                });
            }
        }).start();
    }

    private void applyState(JSONObject data) {
        if (!uiReady()) return;
        Context context = getContext();
        if (context == null) return;
        if (data == null || !data.optBoolean("ok")) {
            renderAccount();
            return;
        }
        int coins = data.optInt("coins", 0);
        NoxilApi.saveCoins(context, coins);
        accountView.setText(getString(R.string.noxil_signed_in_as, NoxilApi.getUsername(context)));
        coinsView.setText(getString(R.string.noxil_coins_format, coins));

        List<Integer> owned = new ArrayList<>();
        JSONArray ownedArray = data.optJSONArray("owned");
        if (ownedArray != null) {
            for (int i = 0; i < ownedArray.length(); i++) {
                owned.add(ownedArray.optInt(i, 0));
            }
        }
        int equipped = data.isNull("equipped") ? 0 : data.optInt("equipped", 0);
        JSONArray listings = data.optJSONArray("listings");
        renderListings(listings == null ? new JSONArray() : listings, owned, equipped, NoxilApi.getUuid(context));
    }

    private void renderListings(JSONArray listings, List<Integer> owned, int equipped, String myUuid) {
        if (!uiReady()) return;
        Context context = getContext();
        if (context == null) return;
        listingsView.removeAllViews();
        if (listings.length() == 0) {
            TextView empty = new TextView(context);
            empty.setText(R.string.noxil_no_capes);
            empty.setTextColor(Color.parseColor("#B2B2B2"));
            listingsView.addView(empty);
            return;
        }
        for (int i = 0; i < listings.length(); i++) {
            final JSONObject cape = listings.optJSONObject(i);
            if (cape == null) continue;
            final int id = cape.optInt("id", 0);
            String name = cape.optString("name", "Cape");
            String author = cape.optString("author", "Player");
            int price = cape.optInt("price", 0);
            String authorUuid = cape.optString("authorUuid", "");
            boolean isMine = !authorUuid.isEmpty() && authorUuid.equalsIgnoreCase(myUuid);
            boolean isOwned = isMine || owned.contains(id);
            boolean isEquipped = equipped == id;

            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, 12, 0, 12);

            TextView info = new TextView(context);
            info.setText(getString(R.string.noxil_cape_info, name, author, price));
            info.setTextColor(Color.WHITE);
            info.setTypeface(Typeface.DEFAULT_BOLD);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(info);

            Button action = new Button(context);
            action.setAllCaps(false);
            if (isEquipped) {
                action.setText(R.string.noxil_unequip);
                action.setOnClickListener(v -> changeCape(id, 0, (Button) v));
            } else if (isOwned) {
                action.setText(R.string.noxil_equip);
                action.setOnClickListener(v -> changeCape(id, 0, (Button) v));
            } else {
                action.setText(getString(R.string.noxil_buy_format, price));
                action.setOnClickListener(v -> changeCape(id, 1, (Button) v));
            }
            row.addView(action);
            listingsView.addView(row);
        }
    }

    private void changeCape(final int capeId, final int mode, final Button button) {
        if (!uiReady()) return;
        final Context context = getContext();
        if (context == null || !NoxilApi.isSignedIn(context)) return;
        final String uuid = NoxilApi.getUuid(context);
        button.setEnabled(false);
        new Thread(() -> {
            try {
                final JSONObject res = mode == 1 ? NoxilApi.buyCape(uuid, capeId) : NoxilApi.equipCape(uuid, capeId);
                final android.app.Activity activity = getActivity();
                if (!isAdded() || activity == null) return;
                activity.runOnUiThread(() -> {
                    if (button.isAttachedToWindow()) button.setEnabled(true);
                    if (res != null && res.optBoolean("ok")) {
                        int msg = mode == 1 ? R.string.noxil_bought : (capeId == 0 ? R.string.noxil_cape_removed : R.string.noxil_equipped);
                        if (uiReady()) {
                            toast(getString(msg), Toast.LENGTH_SHORT);
                            loadState();
                        }
                    } else if (uiReady()) {
                        toast(getString(R.string.noxil_login_error, res == null ? "Error" : res.optString("error", "Error")), Toast.LENGTH_LONG);
                    }
                });
            } catch (final Exception e) {
                final android.app.Activity activity = getActivity();
                if (!isAdded() || activity == null) return;
                activity.runOnUiThread(() -> {
                    if (button.isAttachedToWindow()) button.setEnabled(true);
                    if (uiReady()) toast(getString(R.string.noxil_login_error, String.valueOf(e.getMessage())), Toast.LENGTH_LONG);
                });
            }
        }).start();
    }
}
