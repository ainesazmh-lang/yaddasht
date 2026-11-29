/*
 * Copyright (c) 2026 Mohammad Ainesaz (محمد آینه‌ساز)
 * Email: ainesaz@gmail.com
 * All rights reserved.
 */
package ir.ainesaz.yaddasht;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final int REQ_QUICK_VOICE = 1001;
    private static final int REQ_RECORD_AUDIO = 1002;

    private NoteStore store;
    private List<NoteItem> notes = new ArrayList<>();
    private NoteItem currentNote;

    private View rootContainer;
    private View headerContainer;
    private View dividerHeaderMid;
    private View dividerHeaderBottom;
    private View btnNewNote;
    private ImageButton btnQuickVoice;
    private ImageButton btnThemeToggle;
    private ImageButton btnContinuousVoice;
    private EditText etNote;
    private TextView tvHistoryCount;
    private CheckBox cbAutoVoice;
    private TextView tvListeningStatus;
    private TextView tvCopyrightFooter;

    private boolean suppressTextWatcher = false;
    private float currentFontSizeSp = NoteStore.DEFAULT_FONT_SIZE_SP;
    private int currentThemeMode = NoteStore.THEME_AMBER;

    // Auto-voice on launch & return from background (Back / Home)
    private boolean launchingQuickVoice = false;
    private boolean quickVoiceLaunchedOffline = false;
    private boolean wentToBackground = false;

    // Reusable SpeechRecognizer for fast continuous dictation
    private SpeechRecognizer speechRecognizer;
    private boolean isContinuousListening = false;
    private AudioManager audioManager;
    private boolean isBeepMuted = false;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable restartListeningRunnable = new Runnable() {
        @Override
        public void run() {
            if (isContinuousListening && !isFinishing()) {
                startRecognizerListening(true, false);
            }
        }
    };
    private final Runnable unmuteBeepRunnable = new Runnable() {
        @Override
        public void run() {
            unmuteBeepIfNeeded();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            View decor = getWindow().getDecorView();
            decor.setSystemUiVisibility(decor.getSystemUiVisibility() | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        store = new NoteStore(this);
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

        rootContainer = findViewById(R.id.rootContainer);
        headerContainer = findViewById(R.id.headerContainer);
        dividerHeaderMid = findViewById(R.id.dividerHeaderMid);
        dividerHeaderBottom = findViewById(R.id.dividerHeaderBottom);
        btnNewNote = findViewById(R.id.btnNewNote);
        btnQuickVoice = findViewById(R.id.btnQuickVoice);
        btnThemeToggle = findViewById(R.id.btnThemeToggle);
        btnContinuousVoice = findViewById(R.id.btnContinuousVoice);
        etNote = findViewById(R.id.etNote);
        tvHistoryCount = findViewById(R.id.tvHistoryCount);
        cbAutoVoice = findViewById(R.id.cbAutoVoice);
        tvListeningStatus = findViewById(R.id.tvListeningStatus);
        tvCopyrightFooter = findViewById(R.id.tvCopyrightFooter);

        View btnHistory = findViewById(R.id.btnHistory);
        ImageButton btnHelp = findViewById(R.id.btnHelp);
        ImageButton btnDeleteCurrent = findViewById(R.id.btnDeleteCurrent);
        ImageButton btnClose = findViewById(R.id.btnClose);
        ImageButton btnZoomIn = findViewById(R.id.btnZoomIn);
        ImageButton btnZoomOut = findViewById(R.id.btnZoomOut);

        currentFontSizeSp = store.getFontSizeSp();
        etNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, currentFontSizeSp);

        currentThemeMode = store.getThemeMode();
        applyTheme();

        cbAutoVoice.setChecked(store.isAutoVoiceEnabled());
        cbAutoVoice.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                store.setAutoVoiceEnabled(isChecked);
            }
        });

        loadInitialState();

        etNote.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                if (suppressTextWatcher) {
                    return;
                }
                saveCurrentEditorText(s.toString());
            }
        });

        btnNewNote.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopContinuousVoice();
                onNewNoteClicked();
            }
        });

        btnQuickVoice.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopContinuousVoice();
                startPersianQuickVoiceInput();
            }
        });

        btnContinuousVoice.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isContinuousListening) {
                    stopContinuousVoice();
                } else {
                    requestAndStartContinuousVoice();
                }
            }
        });

        btnHistory.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopContinuousVoice();
                showHistoryDialog();
            }
        });

        btnHelp.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopContinuousVoice();
                showHelpDialog();
            }
        });

        btnDeleteCurrent.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopContinuousVoice();
                deleteNoteImmediately(currentNote.id);
            }
        });

        btnClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopContinuousVoice();
                persistState();
                finish();
            }
        });

        btnThemeToggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                currentThemeMode = (currentThemeMode == NoteStore.THEME_AMBER)
                        ? NoteStore.THEME_NAVY
                        : NoteStore.THEME_AMBER;
                store.setThemeMode(currentThemeMode);
                applyTheme();
            }
        });

        btnZoomIn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                adjustFontSize(NoteStore.FONT_STEP_SP);
            }
        });

        btnZoomOut.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                adjustFontSize(-NoteStore.FONT_STEP_SP);
            }
        });

        if (savedInstanceState == null && store.isAutoVoiceEnabled()) {
            scheduleAutoQuickVoice();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (wentToBackground) {
            wentToBackground = false;
            if (store.isAutoVoiceEnabled() && !launchingQuickVoice) {
                scheduleAutoQuickVoice();
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopContinuousVoice();
        persistState();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (!launchingQuickVoice) {
            wentToBackground = true;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mainHandler.removeCallbacksAndMessages(null);
        unmuteBeepIfNeeded();
        destroyRecognizer();
    }

    private void scheduleAutoQuickVoice() {
        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!isFinishing() && !isContinuousListening && !launchingQuickVoice) {
                    startPersianQuickVoiceInput();
                }
            }
        }, 260);
    }

    private boolean isNetworkAvailable() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Network active = cm.getActiveNetwork();
            if (active == null) {
                return false;
            }
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        }
        return true;
    }

    // --- Theme Switching ---

    private void applyTheme() {
        boolean isAmber = (currentThemeMode == NoteStore.THEME_AMBER);

        int bgPaper = getColorCompat(isAmber ? R.color.amber_bg_paper : R.color.navy_bg_paper);
        int bgHeader = getColorCompat(isAmber ? R.color.amber_bg_header : R.color.navy_bg_header);
        int divider = getColorCompat(isAmber ? R.color.amber_divider : R.color.navy_divider);
        int accent = getColorCompat(isAmber ? R.color.amber_accent : R.color.navy_accent);
        int textPrimary = getColorCompat(isAmber ? R.color.amber_text_primary : R.color.navy_text_primary);

        rootContainer.setBackgroundColor(bgPaper);
        headerContainer.setBackgroundColor(bgHeader);
        dividerHeaderMid.setBackgroundColor(divider);
        dividerHeaderBottom.setBackgroundColor(divider);
        tvCopyrightFooter.setBackgroundColor(bgPaper);

        getWindow().setStatusBarColor(bgHeader);
        getWindow().setNavigationBarColor(bgPaper);

        btnNewNote.setBackgroundResource(isAmber ? R.drawable.bg_btn_primary_amber : R.drawable.bg_btn_primary_navy);
        btnQuickVoice.setImageResource(isAmber ? R.drawable.ic_mic_amber : R.drawable.ic_mic_navy);
        btnThemeToggle.setImageResource(isAmber ? R.drawable.ic_theme_switch_amber : R.drawable.ic_theme_switch_navy);

        tvHistoryCount.setTextColor(textPrimary);
        cbAutoVoice.setTextColor(textPrimary);
        cbAutoVoice.setButtonTintList(ColorStateList.valueOf(accent));
        etNote.setTextColor(textPrimary);

        tvListeningStatus.setBackgroundResource(isAmber ? R.drawable.bg_listening_pill_amber : R.drawable.bg_listening_pill_navy);
        tvListeningStatus.setTextColor(textPrimary);

        if (!isContinuousListening) {
            btnContinuousVoice.setBackgroundResource(isAmber ? R.drawable.bg_fab_amber : R.drawable.bg_fab_navy);
        }
    }

    private int getColorCompat(int resId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return getColor(resId);
        }
        return getResources().getColor(resId);
    }

    private void adjustFontSize(float delta) {
        currentFontSizeSp = Math.max(
                NoteStore.MIN_FONT_SIZE_SP,
                Math.min(NoteStore.MAX_FONT_SIZE_SP, currentFontSizeSp + delta)
        );
        etNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, currentFontSizeSp);
        store.setFontSizeSp(currentFontSizeSp);
    }

    // --- Quick Voice Input (Header Mic: RecognizerIntent with offline preference when offline) ---

    private void startPersianQuickVoiceInput() {
        boolean online = isNetworkAvailable();
        quickVoiceLaunchedOffline = !online;

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fa-IR");
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.voice_prompt));
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 10000L);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 5000L);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 5000L);
        if (!online) {
            intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        }

        try {
            launchingQuickVoice = true;
            startActivityForResult(intent, REQ_QUICK_VOICE);
        } catch (ActivityNotFoundException e) {
            launchingQuickVoice = false;
            Toast.makeText(this, R.string.voice_not_available, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_QUICK_VOICE) {
            launchingQuickVoice = false;
            if (resultCode == RESULT_OK && data != null) {
                ArrayList<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (results != null && !results.isEmpty()) {
                    String spoken = results.get(0);
                    if (spoken != null && !spoken.trim().isEmpty()) {
                        insertSpokenText(spoken.trim());
                    }
                }
            } else if (quickVoiceLaunchedOffline && !isNetworkAvailable()) {
                Toast.makeText(this, R.string.voice_offline_needed, Toast.LENGTH_SHORT).show();
            }
            quickVoiceLaunchedOffline = false;
        }
    }

    // --- Fast Continuous Voice Input (Reuses single SpeechRecognizer instance) ---

    private void requestAndStartContinuousVoice() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            startPersianQuickVoiceInput();
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_RECORD_AUDIO);
            return;
        }
        startContinuousVoice();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_RECORD_AUDIO) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startContinuousVoice();
            } else {
                Toast.makeText(this, R.string.mic_permission_needed, Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void startContinuousVoice() {
        isContinuousListening = true;
        updateContinuousMicUi(true);
        startRecognizerListening(true, false);
    }

    private void stopContinuousVoice() {
        isContinuousListening = false;
        mainHandler.removeCallbacks(restartListeningRunnable);
        mainHandler.removeCallbacks(unmuteBeepRunnable);
        unmuteBeepIfNeeded();
        updateContinuousMicUi(false);
        if (speechRecognizer != null) {
            try {
                speechRecognizer.cancel();
            } catch (Exception ignored) {
            }
        }
    }

    private void destroyRecognizer() {
        if (speechRecognizer != null) {
            try {
                speechRecognizer.destroy();
            } catch (Exception ignored) {
            }
            speechRecognizer = null;
        }
    }

    private void muteBeepBriefly() {
        if (audioManager == null || isBeepMuted) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                audioManager.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_MUTE, 0);
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0);
                isBeepMuted = true;
                mainHandler.removeCallbacks(unmuteBeepRunnable);
                mainHandler.postDelayed(unmuteBeepRunnable, 360);
            }
        } catch (Exception ignored) {
        }
    }

    private void unmuteBeepIfNeeded() {
        if (audioManager == null || !isBeepMuted) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                audioManager.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_UNMUTE, 0);
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
            }
        } catch (Exception ignored) {
        }
        isBeepMuted = false;
    }

    private void updateContinuousMicUi(boolean listening) {
        boolean isAmber = (currentThemeMode == NoteStore.THEME_AMBER);
        if (listening) {
            btnContinuousVoice.setBackgroundResource(R.drawable.bg_fab_recording);
            btnContinuousVoice.setImageResource(R.drawable.ic_stop_white);
            tvListeningStatus.setBackgroundResource(isAmber ? R.drawable.bg_listening_pill_amber : R.drawable.bg_listening_pill_navy);
            tvListeningStatus.setTextColor(getColorCompat(isAmber ? R.color.amber_text_primary : R.color.navy_text_primary));
            tvListeningStatus.setText(R.string.listening_status);
            tvListeningStatus.setVisibility(View.VISIBLE);
        } else {
            btnContinuousVoice.setBackgroundResource(isAmber ? R.drawable.bg_fab_amber : R.drawable.bg_fab_navy);
            btnContinuousVoice.setImageResource(R.drawable.ic_mic_white);
            btnContinuousVoice.setScaleX(1.0f);
            btnContinuousVoice.setScaleY(1.0f);
            tvListeningStatus.setVisibility(View.GONE);
        }
    }

    private void ensureRecognizerInitialized() {
        if (speechRecognizer != null) {
            return;
        }
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
        speechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override
            public void onReadyForSpeech(Bundle params) {
                if (isContinuousListening) {
                    tvListeningStatus.setText(R.string.listening_status);
                }
            }

            @Override
            public void onBeginningOfSpeech() {}

            @Override
            public void onRmsChanged(float rmsdB) {
                if (!isContinuousListening) {
                    return;
                }
                float clamped = Math.max(0f, Math.min(10f, rmsdB));
                float scale = 1.0f + (clamped / 10f) * 0.16f;
                btnContinuousVoice.setScaleX(scale);
                btnContinuousVoice.setScaleY(scale);
            }

            @Override
            public void onBufferReceived(byte[] buffer) {}

            @Override
            public void onEndOfSpeech() {
                if (isContinuousListening) {
                    btnContinuousVoice.setScaleX(1.0f);
                    btnContinuousVoice.setScaleY(1.0f);
                }
            }

            @Override
            public void onError(int error) {
                if (!isContinuousListening) {
                    return;
                }
                btnContinuousVoice.setScaleX(1.0f);
                btnContinuousVoice.setScaleY(1.0f);
                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    scheduleRestartListening();
                } else if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT) {
                    startRecognizerListening(true, true);
                } else if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    stopContinuousVoice();
                    Toast.makeText(MainActivity.this, R.string.mic_permission_needed, Toast.LENGTH_SHORT).show();
                } else if (!isNetworkAvailable()) {
                    stopContinuousVoice();
                    Toast.makeText(MainActivity.this, R.string.voice_offline_needed, Toast.LENGTH_SHORT).show();
                } else {
                    stopContinuousVoice();
                    Toast.makeText(MainActivity.this, R.string.voice_network_error, Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onResults(Bundle results) {
                if (results != null) {
                    ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (matches != null && !matches.isEmpty()) {
                        String spoken = matches.get(0);
                        if (spoken != null && !spoken.trim().isEmpty()) {
                            insertSpokenText(spoken.trim());
                        }
                    }
                }
                if (isContinuousListening) {
                    tvListeningStatus.setText(R.string.listening_status);
                    scheduleRestartListening();
                }
            }

            @Override
            public void onPartialResults(Bundle partialResults) {
                if (!isContinuousListening || partialResults == null) {
                    return;
                }
                ArrayList<String> partial = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (partial != null && !partial.isEmpty()) {
                    String liveText = partial.get(0);
                    if (liveText != null && !liveText.trim().isEmpty()) {
                        tvListeningStatus.setText("• " + liveText.trim());
                    }
                }
            }

            @Override
            public void onEvent(int eventType, Bundle params) {}
        });
    }

    private void startRecognizerListening(boolean silentStart, boolean forceRecreate) {
        if (!isContinuousListening) {
            return;
        }
        if (silentStart) {
            muteBeepBriefly();
        }
        if (forceRecreate) {
            destroyRecognizer();
        }
        ensureRecognizerInitialized();

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fa-IR");
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 15000L);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 6000L);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 6000L);
        if (!isNetworkAvailable()) {
            intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        }

        try {
            speechRecognizer.startListening(intent);
        } catch (Exception e) {
            stopContinuousVoice();
            Toast.makeText(this, R.string.voice_not_available, Toast.LENGTH_SHORT).show();
        }
    }

    private void scheduleRestartListening() {
        mainHandler.removeCallbacks(restartListeningRunnable);
        mainHandler.postDelayed(restartListeningRunnable, 80);
    }

    private void openPhoneVoiceSettings() {
        try {
            startActivity(new Intent("android.settings.VOICE_INPUT_SETTINGS"));
            Toast.makeText(this, R.string.offline_settings_opened, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception ignored) {
            }
        }
    }

    private void showOfflineVoiceGuideDialog() {
        final Dialog dialog = new Dialog(this, R.style.SheetDialogTheme);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_offline_voice);

        View root = dialog.findViewById(R.id.dialogOfflineRoot);
        TextView btnOpenSettings = dialog.findViewById(R.id.btnOpenVoiceSettings);

        boolean isAmber = (currentThemeMode == NoteStore.THEME_AMBER);
        root.setBackgroundResource(isAmber ? R.drawable.bg_dialog_card_amber : R.drawable.bg_dialog_card_navy);
        btnOpenSettings.setBackgroundResource(isAmber ? R.drawable.bg_btn_primary_amber : R.drawable.bg_btn_primary_navy);

        Window window = dialog.getWindow();
        if (window != null) {
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.92f);
            window.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
        }

        ImageButton btnCloseOffline = dialog.findViewById(R.id.btnCloseOffline);
        btnCloseOffline.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        btnOpenSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPhoneVoiceSettings();
            }
        });

        dialog.show();
    }

    private void insertSpokenText(String spoken) {
        Editable editable = etNote.getText();
        int start = Math.max(0, etNote.getSelectionStart());
        int end = Math.max(0, etNote.getSelectionEnd());
        if (start > end) {
            int tmp = start;
            start = end;
            end = tmp;
        }
        StringBuilder toInsert = new StringBuilder();
        if (start > 0) {
            char prev = editable.charAt(start - 1);
            if (!Character.isWhitespace(prev)) {
                toInsert.append(' ');
            }
        }
        toInsert.append(spoken);
        if (end < editable.length()) {
            char next = editable.charAt(end);
            if (!Character.isWhitespace(next)) {
                toInsert.append(' ');
            }
        }
        editable.replace(start, end, toInsert.toString());
        int newCursor = Math.min(start + toInsert.length(), editable.length());
        etNote.setSelection(newCursor);
        etNote.requestFocus();
    }

    private void copyToClipboard(String label, String text, int toastResId) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            ClipData clip = ClipData.newPlainText(label, text);
            clipboard.setPrimaryClip(clip);
            Toast.makeText(this, toastResId, Toast.LENGTH_SHORT).show();
        }
    }

    // --- Notes State, History & Help Dialogs ---

    private void loadInitialState() {
        notes = store.loadNotes();
        String activeId = store.getActiveNoteId();
        NoteItem found = null;

        if (activeId != null) {
            for (NoteItem item : notes) {
                if (activeId.equals(item.id)) {
                    found = item;
                    break;
                }
            }
        }

        if (found == null && !notes.isEmpty()) {
            found = notes.get(0);
        }

        if (found == null) {
            currentNote = store.createBlankNote();
            store.setActiveNoteId(currentNote.id);
        } else {
            currentNote = found;
            store.setActiveNoteId(currentNote.id);
        }

        displayCurrentNote();
        updateHistoryCountLabel();
    }

    private void displayCurrentNote() {
        suppressTextWatcher = true;
        etNote.setText(currentNote.text);
        etNote.setSelection(etNote.getText().length());
        etNote.requestFocus();
        suppressTextWatcher = false;
    }

    private void saveCurrentEditorText(String text) {
        currentNote.text = text;
        currentNote.updatedAt = System.currentTimeMillis();

        boolean existsInList = false;
        for (int i = 0; i < notes.size(); i++) {
            if (notes.get(i).id.equals(currentNote.id)) {
                existsInList = true;
                break;
            }
        }

        if (!text.trim().isEmpty()) {
            if (!existsInList) {
                notes.add(0, currentNote);
            }
        } else if (existsInList) {
            removeById(currentNote.id);
        }

        persistState();
        updateHistoryCountLabel();
    }

    private void onNewNoteClicked() {
        if (currentNote.text.trim().isEmpty()) {
            etNote.requestFocus();
            return;
        }
        persistState();
        currentNote = store.createBlankNote();
        store.setActiveNoteId(currentNote.id);
        displayCurrentNote();
        updateHistoryCountLabel();
    }

    private void deleteNoteImmediately(String noteId) {
        boolean deletingCurrent = currentNote != null && currentNote.id.equals(noteId);
        removeById(noteId);

        if (deletingCurrent) {
            if (!notes.isEmpty()) {
                NoteStore.sortNewestFirst(notes);
                currentNote = notes.get(0);
            } else {
                currentNote = store.createBlankNote();
            }
            store.setActiveNoteId(currentNote.id);
            displayCurrentNote();
        }

        persistState();
        updateHistoryCountLabel();
    }

    private void removeById(String noteId) {
        for (int i = notes.size() - 1; i >= 0; i--) {
            if (notes.get(i).id.equals(noteId)) {
                notes.remove(i);
            }
        }
    }

    private void persistState() {
        store.saveNotes(notes);
        if (currentNote != null) {
            store.setActiveNoteId(currentNote.id);
        }
    }

    private void updateHistoryCountLabel() {
        String base = getString(R.string.btn_history);
        if (notes.isEmpty()) {
            tvHistoryCount.setText(base);
        } else {
            tvHistoryCount.setText(base + " (" + PersianDateUtil.toPersianDigits(String.valueOf(notes.size())) + ")");
        }
    }

    private void showHelpDialog() {
        final Dialog dialog = new Dialog(this, R.style.SheetDialogTheme);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_help);

        View root = dialog.findViewById(R.id.dialogHelpRoot);
        View supportBox = dialog.findViewById(R.id.supportBox);
        TextView btnCopyCard = dialog.findViewById(R.id.btnCopyCard);
        TextView btnOfflineVoiceSetup = dialog.findViewById(R.id.btnOfflineVoiceSetup);

        boolean isAmber = (currentThemeMode == NoteStore.THEME_AMBER);
        root.setBackgroundResource(isAmber ? R.drawable.bg_dialog_card_amber : R.drawable.bg_dialog_card_navy);
        supportBox.setBackgroundResource(isAmber ? R.drawable.bg_support_box_amber : R.drawable.bg_support_box_navy);
        btnCopyCard.setBackgroundResource(isAmber ? R.drawable.bg_btn_primary_amber : R.drawable.bg_btn_primary_navy);
        btnOfflineVoiceSetup.setBackgroundResource(isAmber ? R.drawable.bg_btn_outline_amber : R.drawable.bg_btn_outline_navy);
        btnOfflineVoiceSetup.setTextColor(getColorCompat(isAmber ? R.color.amber_accent : R.color.navy_accent));

        Window window = dialog.getWindow();
        if (window != null) {
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.92f);
            int maxHeight = (int) (getResources().getDisplayMetrics().heightPixels * 0.82f);
            window.setLayout(width, maxHeight);
        }

        ImageButton btnCloseHelp = dialog.findViewById(R.id.btnCloseHelp);
        btnCloseHelp.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        btnOfflineVoiceSetup.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showOfflineVoiceGuideDialog();
            }
        });

        btnCopyCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyToClipboard("CardNumber", getString(R.string.support_card_raw), R.string.card_copied_toast);
            }
        });

        dialog.show();
    }

    private void showHistoryDialog() {
        final Dialog dialog = new Dialog(this, R.style.SheetDialogTheme);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_history);

        View root = dialog.findViewById(R.id.dialogHistoryRoot);
        boolean isAmber = (currentThemeMode == NoteStore.THEME_AMBER);
        root.setBackgroundResource(isAmber ? R.drawable.bg_dialog_card_amber : R.drawable.bg_dialog_card_navy);

        Window window = dialog.getWindow();
        if (window != null) {
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.92f);
            window.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
        }

        final ListView lvHistory = dialog.findViewById(R.id.lvHistory);
        final TextView tvEmpty = dialog.findViewById(R.id.tvEmptyHistory);
        ImageButton btnCloseHistory = dialog.findViewById(R.id.btnCloseHistory);

        btnCloseHistory.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        NoteStore.sortNewestFirst(notes);

        final HistoryAdapter adapter = new HistoryAdapter(dialog, lvHistory, tvEmpty);
        lvHistory.setAdapter(adapter);
        refreshDialogEmptyState(lvHistory, tvEmpty);

        dialog.show();
    }

    private void refreshDialogEmptyState(ListView lv, TextView tvEmpty) {
        if (notes.isEmpty()) {
            lv.setVisibility(View.GONE);
            tvEmpty.setVisibility(View.VISIBLE);
        } else {
            lv.setVisibility(View.VISIBLE);
            tvEmpty.setVisibility(View.GONE);
        }
    }

    private class HistoryAdapter extends BaseAdapter {
        private final Dialog dialog;
        private final ListView listView;
        private final TextView emptyView;

        HistoryAdapter(Dialog dialog, ListView listView, TextView emptyView) {
            this.dialog = dialog;
            this.listView = listView;
            this.emptyView = emptyView;
        }

        @Override
        public int getCount() {
            return notes.size();
        }

        @Override
        public NoteItem getItem(int position) {
            return notes.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View view = convertView;
            if (view == null) {
                view = LayoutInflater.from(MainActivity.this).inflate(R.layout.item_history_note, parent, false);
            }

            final NoteItem item = getItem(position);
            View itemRoot = view.findViewById(R.id.itemRoot);
            TextView tvTitle = view.findViewById(R.id.tvNoteTitle);
            TextView tvMeta = view.findViewById(R.id.tvNoteMeta);
            ImageButton btnCopy = view.findViewById(R.id.btnCopyItem);
            ImageButton btnDelete = view.findViewById(R.id.btnDeleteItem);

            boolean isActive = currentNote != null && item.id.equals(currentNote.id);
            boolean isAmber = (currentThemeMode == NoteStore.THEME_AMBER);
            if (isActive) {
                itemRoot.setBackgroundResource(isAmber ? R.drawable.bg_history_item_active_amber : R.drawable.bg_history_item_active_navy);
            } else {
                itemRoot.setBackgroundResource(R.drawable.bg_history_item);
            }

            tvTitle.setText(item.getFirstLine(getString(R.string.untitled_note)));
            String dateStr = PersianDateUtil.formatTimestamp(item.updatedAt);
            if (isActive) {
                tvMeta.setText(getString(R.string.active_badge) + "  •  " + dateStr);
            } else {
                tvMeta.setText(dateStr);
            }

            itemRoot.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    currentNote = item;
                    store.setActiveNoteId(currentNote.id);
                    displayCurrentNote();
                    dialog.dismiss();
                }
            });

            btnCopy.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    copyToClipboard("Note", item.text, R.string.note_copied_toast);
                }
            });

            btnDelete.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    deleteNoteImmediately(item.id);
                    notifyDataSetChanged();
                    refreshDialogEmptyState(listView, emptyView);
                }
            });

            return view;
        }
    }
}
