package com.example.smartglassestts;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.AsyncTask;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.util.Log;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private ImageView preview, micIcon;
    private TextView statusView, debugNote;
    private TextToSpeech tts;

    private static final String CAMERA_URL = "http://10.218.56.188/capture"; // Change IP when needed
    private static final int VOICE_CODE = 101;
    private boolean isListening = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        preview = findViewById(R.id.preview);
        micIcon = findViewById(R.id.micIcon);
        statusView = findViewById(R.id.statusView);
        debugNote = findViewById(R.id.debugNote);

        ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, 1);

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(Locale.UK);
                speak("Welcome to Smart Glasses. Say capture to begin or stop to pause.");
                startListening();
            }
        });
    }

    private void startListening() {
        if (isListening) return;
        isListening = true;
        debugNote.setText("Listening for voice commands...");

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Say capture or stop");

        try {
            startActivityForResult(intent, VOICE_CODE);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Speech recognition not supported", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        isListening = false;

        if (requestCode == VOICE_CODE && resultCode == RESULT_OK && data != null) {
            List<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (results != null && !results.isEmpty()) {
                String command = results.get(0).toLowerCase(Locale.ROOT);
                statusView.setText("Command: " + command);

                if (command.contains("capture")) {
                    speak("Capturing image now.");
                    new FetchAndProcessImageTask().execute(CAMERA_URL);
                } else if (command.contains("stop")) {
                    speak("Stopped listening. Say start to resume.");
                } else if (command.contains("start")) {
                    speak("Listening resumed. Say capture to take picture.");
                    startListening();
                } else {
                    speak("Command not recognized. Please say capture or stop.");
                    startListening();
                }
            }
        } else {
            speak("I didn't hear anything. Say capture or stop.");
            startListening();
        }
    }

    private class FetchAndProcessImageTask extends AsyncTask<String, Void, Bitmap> {
        @Override
        protected Bitmap doInBackground(String... urls) {
            try {
                URL url = new URL(urls[0]);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.connect();
                InputStream inputStream = conn.getInputStream();
                Bitmap bmp = BitmapFactory.decodeStream(inputStream);
                inputStream.close();
                conn.disconnect();
                return bmp;
            } catch (Exception e) {
                Log.e("SmartGlass", "Error fetching image: " + e.getMessage());
                return null;
            }
        }

        @Override
        protected void onPostExecute(Bitmap bitmap) {
            if (bitmap != null) {
                preview.setImageBitmap(bitmap);
                statusView.setText("Image captured. Reading text...");
                processOCR(bitmap);
            } else {
                speak("Failed to capture image. Please try again.");
                startListening();
            }
        }
    }

    private void processOCR(Bitmap bitmap) {
        InputImage image = InputImage.fromBitmap(bitmap, 0);
        com.google.mlkit.vision.text.TextRecognizer recognizer =
                TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);

        recognizer.process(image)
                .addOnSuccessListener(result -> {
                    String text = result.getText();
                    if (!text.isEmpty()) {
                        speak("Detected text is: " + text);
                        statusView.setText(text);
                    } else {
                        speak("No text detected. Try again.");
                    }
                    startListening();
                })
                .addOnFailureListener(e -> {
                    speak("Text recognition failed.");
                    startListening();
                });
    }

    private void speak(String msg) {
        if (tts != null) {
            tts.speak(msg, TextToSpeech.QUEUE_FLUSH, null, null);
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }
}
