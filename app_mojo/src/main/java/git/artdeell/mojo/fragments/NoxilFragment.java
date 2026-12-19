package git.artdeell.mojo.fragments;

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

    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            if (!active || !isAdded()) return;
            final String code = pendingDeviceCode;
            if (code.isEmpty()) return;
            new Thread(() -> {
                try {
                    final JSONObject data = NoxilApi.pollDeviceLogin(code);
                    if (!isAdded()) return;
                    requireActivity().runOnUiThread(() -> handlePoll(data, code));
                } catch (final Exception e) {
                    if (!isAdded()) return;
                    requireActivity().runOnUiThread(() -> {
                        if (!active || !isAdded()) return;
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
        renderAccount();
        if (NoxilApi.isSignedIn(requireContext())) loadState();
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
        super.onDestroyView();
    }

    private void renderAccount() {
        if (accountView == null || !isAdded()) return;
        boolean signedIn = NoxilApi.isSignedIn(requireContext());
        if (signedIn) {
            accountView.setText(getString(R.string.noxil_signed_in_as, NoxilApi.getUsername(requireContext())));
            coinsView.setText(getString(R.string.noxil_coins_format, NoxilApi.getCoins(requireContext())));
            signInButton.setVisibility(View.GONE);
            logoutButton.setVisibility(View.VISIBLE);
        } else {
            accountView.setText(R.string.noxil_not_signed_in);
            coinsView.setText("");
            signInButton.setVisibility(View.VISIBLE);
            logoutButton.setVisibility(View.GONE);
            codeView.setVisibility(View.GONE);
            openLinkButton.setVisibility(View.GONE);
            loginStatusView.setText("");
            listingsView.removeAllViews();
        }
    }

    private void startLogin() {
        signInButton.setEnabled(false);
        loginStatusView.setText(R.string.noxil_contacting_microsoft);
        new Thread(() -> {
            try {
                final JSONObject data = NoxilApi.startDeviceLogin();
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    if (isAdded()) handleStart(data);
                });
            } catch (final Exception e) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    if (!isAdded()) return;
                    signInButton.setEnabled(true);
                    loginStatusView.setText(getString(R.string.noxil_login_error, String.valueOf(e.getMessage())));
                });
            }
        }).start();
    }

    private void handleStart(JSONObject data) {
        if (!isAdded()) return;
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
        if (!active || !isAdded()) return;
        JSONObject profile = data == null ? null : data.optJSONObject("profile");
        if (data != null && data.optBoolean("ok") && profile != null) {
            pendingDeviceCode = "";
            handler.removeCallbacks(pollTask);
            String uuid = profile.optString("uuid", "");
            String username = profile.optString("username", "Player");
            String skinUrl = profile.optString("skinUrl", "");
            NoxilApi.saveAccount(requireContext(), uuid, username, skinUrl);
            new Thread(() -> NoxilApi.rememberUser(uuid, username)).start();
            codeView.setVisibility(View.GONE);
            openLinkButton.setVisibility(View.GONE);
            loginStatusView.setText(getString(R.string.noxil_welcome, NoxilApi.getUsername(requireContext())));
            Toast.makeText(requireContext(), getString(R.string.noxil_welcome, NoxilApi.getUsername(requireContext())), Toast.LENGTH_SHORT).show();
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
        pendingDeviceCode = "";
        handler.removeCallbacks(pollTask);
        NoxilApi.clearAccount(requireContext());
        renderAccount();
        Toast.makeText(requireContext(), R.string.noxil_signed_out, Toast.LENGTH_SHORT).show();
    }

    private void loadState() {
        if (!isAdded() || !NoxilApi.isSignedIn(requireContext())) return;
        final String uuid = NoxilApi.getUuid(requireContext());
        coinsView.setText(R.string.noxil_loading);
        new Thread(() -> {
            try {
                final JSONObject data = NoxilApi.fetchState(uuid);
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> applyState(data));
            } catch (final Exception e) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    if (!isAdded()) return;
                    renderAccount();
                    if (active) Toast.makeText(requireContext(), getString(R.string.noxil_login_error, String.valueOf(e.getMessage())), Toast.LENGTH_SHORT).show();
                });
            }
        }).start();
    }

    private void applyState(JSONObject data) {
        if (!isAdded()) return;
        if (data == null || !data.optBoolean("ok")) {
            renderAccount();
            return;
        }
        int coins = data.optInt("coins", 0);
        NoxilApi.saveCoins(requireContext(), coins);
        accountView.setText(getString(R.string.noxil_signed_in_as, NoxilApi.getUsername(requireContext())));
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
        renderListings(listings == null ? new JSONArray() : listings, owned, equipped, NoxilApi.getUuid(requireContext()));
    }

    private void renderListings(JSONArray listings, List<Integer> owned, int equipped, String myUuid) {
        listingsView.removeAllViews();
        if (listings.length() == 0) {
            TextView empty = new TextView(requireContext());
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

            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, 12, 0, 12);

            TextView info = new TextView(requireContext());
            info.setText(getString(R.string.noxil_cape_info, name, author, price));
            info.setTextColor(Color.WHITE);
            info.setTypeface(Typeface.DEFAULT_BOLD);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(info);

            Button action = new Button(requireContext());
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
        if (!isAdded() || !NoxilApi.isSignedIn(requireContext())) return;
        final String uuid = NoxilApi.getUuid(requireContext());
        button.setEnabled(false);
        new Thread(() -> {
            try {
                final JSONObject res = mode == 1 ? NoxilApi.buyCape(uuid, capeId) : NoxilApi.equipCape(uuid, capeId);
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    if (button.isAttachedToWindow()) button.setEnabled(true);
                    if (res != null && res.optBoolean("ok")) {
                        int msg = mode == 1 ? R.string.noxil_bought : (capeId == 0 ? R.string.noxil_cape_removed : R.string.noxil_equipped);
                        if (isAdded()) Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
                        loadState();
                    } else {
                        if (isAdded()) Toast.makeText(requireContext(), getString(R.string.noxil_login_error, res == null ? "Error" : res.optString("error", "Error")), Toast.LENGTH_LONG).show();
                    }
                });
            } catch (final Exception e) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    if (button.isAttachedToWindow()) button.setEnabled(true);
                    if (isAdded()) Toast.makeText(requireContext(), getString(R.string.noxil_login_error, String.valueOf(e.getMessage())), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }
}
