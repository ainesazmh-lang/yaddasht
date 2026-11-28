/*
 * Copyright (c) 2026 Mohammad Hassan Ainesaz (محمد حسن آینه‌ساز)
 * Email: ainesaz@gmail.com
 * All rights reserved.
 */
package ir.ainesaz.yaddasht;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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

    private EditText etNote;
    private TextView tvHistoryCount;
    private CheckBox cbAutoVoice;
    private ImageButton btnContinuousVoice;
    private TextView tvListeningStatus;

    private boolean suppressTextWatcher = false;
    private float currentFontSizeSp = NoteStore.DEFAULT_FONT_SIZE_SP;

    private SpeechRecognizer speechRecognizer;
    private boolean isContinuousListening = false;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable restartListeningRunnable = new Runnable() {
        @Override
        public void run() {
            if (isContinuousListening && !isFinishing()) {
                beginRecognizerSession();
            }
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
        etNote = findViewById(R.id.etNote);
        tvHistoryCount = findViewById(R.id.tvHistoryCount);
        cbAutoVoice = findViewById(R.id.cbAutoVoice);
        btnContinuousVoice = findViewById(R.id.btnContinuousVoice);
        tvListeningStatus = findViewById(R.id.tvListeningStatus);

        View btnNewNote = findViewById(R.id.btnNewNote);
        ImageButton btnQuickVoice = findViewById(R.id.btnQuickVoice);
        View btnHistory = findViewById(R.id.btnHistory);
        ImageButton btnDeleteCurrent = findViewById(R.id.btnDeleteCurrent);
        ImageButton btnClose = findViewById(R.id.btnClose);
        ImageButton btnZoomIn = findViewById(R.id.btnZoomIn);
        ImageButton btnZoomOut = findViewById(R.id.btnZoomOut);

        currentFontSizeSp = store.getFontSizeSp();
        etNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, currentFontSizeSp);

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
            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!isFinishing()) {
                        startPersianQuickVoiceInput();
                    }
                }
            }, 280);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopContinuousVoice();
        persistState();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mainHandler.removeCallbacksAndMessages(null);
        destroyRecognizer();
    }

    private void adjustFontSize(float delta) {
        currentFontSizeSp = Math.max(
                NoteStore.MIN_FONT_SIZE_SP,
                Math.min(NoteStore.MAX_FONT_SIZE_SP, currentFontSizeSp + delta)
        );
        etNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, currentFontSizeSp);
        store.setFontSizeSp(currentFontSizeSp);
    }

    // --- Quick Voice Input (Header Mic: Google Popup RecognizerIntent) ---

    private void startPersianQuickVoiceInput() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fa-IR");
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.voice_prompt));
        try {
            startActivityForResult(intent, REQ_QUICK_VOICE);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.voice_not_available, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_QUICK_VOICE && resultCode == RESULT_OK && data != null) {
            ArrayList<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (results != null && !results.isEmpty()) {
                String spoken = results.get(0);
                if (spoken != null && !spoken.trim().isEmpty()) {
                    insertSpokenText(spoken.trim());
                }
            }
        }
    }

    // --- Continuous Voice Input (Bottom-Right FAB: In-App SpeechRecognizer) ---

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
        beginRecognizerSession();
    }

    private void stopContinuousVoice() {
        isContinuousListening = false;
        mainHandler.removeCallbacks(restartListeningRunnable);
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

    private void updateContinuousMicUi(boolean listening) {
        if (listening) {
            btnContinuousVoice.setBackgroundResource(R.drawable.bg_fab_mic_active);
            btnContinuousVoice.setImageResource(R.drawable.ic_stop_white);
            tvListeningStatus.setVisibility(View.VISIBLE);
        } else {
            btnContinuousVoice.setBackgroundResource(R.drawable.bg_fab_mic);
            btnContinuousVoice.setImageResource(R.drawable.ic_mic_white);
            tvListeningStatus.setVisibility(View.GONE);
        }
    }

    private void beginRecognizerSession() {
        if (!isContinuousListening) {
            return;
        }
        destroyRecognizer();
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
        speechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override
            public void onReadyForSpeech(Bundle params) {}

            @Override
            public void onBeginningOfSpeech() {}

            @Override
            public void onRmsChanged(float rmsdB) {}

            @Override
            public void onBufferReceived(byte[] buffer) {}

            @Override
            public void onEndOfSpeech() {}

            @Override
            public void onError(int error) {
                if (!isContinuousListening) {
                    return;
                }
                if (error == SpeechRecognizer.ERROR_NO_MATCH
                        || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                        || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                        || error == SpeechRecognizer.ERROR_CLIENT) {
                    scheduleRestartListening();
                } else if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    stopContinuousVoice();
                    Toast.makeText(MainActivity.this, R.string.mic_permission_needed, Toast.LENGTH_SHORT).show();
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
                    scheduleRestartListening();
                }
            }

            @Override
            public void onPartialResults(Bundle partialResults) {}

            @Override
            public void onEvent(int eventType, Bundle params) {}
        });

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fa-IR");
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);

        try {
            speechRecognizer.startListening(intent);
        } catch (Exception e) {
            stopContinuousVoice();
            Toast.makeText(this, R.string.voice_not_available, Toast.LENGTH_SHORT).show();
        }
    }

    private void scheduleRestartListening() {
        mainHandler.removeCallbacks(restartListeningRunnable);
        mainHandler.postDelayed(restartListeningRunnable, 220);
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

    // --- Notes State & History ---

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

    private void showHistoryDialog() {
        final Dialog dialog = new Dialog(this, R.style.HistoryDialogTheme);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_history);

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
            ImageButton btnDelete = view.findViewById(R.id.btnDeleteItem);

            boolean isActive = currentNote != null && item.id.equals(currentNote.id);
            itemRoot.setBackgroundResource(isActive ? R.drawable.bg_history_item_active : R.drawable.bg_history_item);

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
