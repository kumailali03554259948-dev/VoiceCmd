package com.mk.voicecmd;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.speech.RecognizerIntent;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int REQ_SPEECH = 100;
    private static final int REQ_PERMS = 200;

    private TextView statusText;
    private Button speakButton;

    // Words that mean "call" in English, Urdu and Hindi
    private static final String[] CALL_WORDS = {
        "call", "phone", "dial",
        "\u06A9\u0627\u0644", "\u0641\u0648\u0646", "\u0645\u0644\u0627\u0624", "\u0645\u0644\u0627\u0648",
        "\u0915\u0949\u0932", "\u092B\u094B\u0928", "\u092B\u093C\u094B\u0928", "\u092E\u093F\u0932\u093E\u0913"
    };

    // Words removed from the command so only the contact name is left
    private static final String[] FILLER_WORDS = {
        "\u06A9\u0648", "\u06A9\u0631\u0648", "\u0645\u0644\u0627\u0624", "\u0645\u0644\u0627\u0648",
        "\u06A9\u0627\u0644", "\u0641\u0648\u0646", "\u067E\u0631",
        "\u0915\u094B", "\u0915\u0930\u094B", "\u092E\u093F\u0932\u093E\u0913",
        "\u0915\u0949\u0932", "\u092B\u094B\u0928", "\u092B\u093C\u094B\u0928", "\u092A\u0930",
        "call", "phone", "dial", "to", "please"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.main);

        statusText = (TextView) findViewById(R.id.statusText);
        speakButton = (Button) findViewById(R.id.speakButton);

        speakButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (hasAllPermissions()) {
                    startListening();
                } else {
                    requestAllPermissions();
                }
            }
        });
    }

    private boolean hasAllPermissions() {
        if (Build.VERSION.SDK_INT < 23) return true;
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            && checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
            && checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestAllPermissions() {
        if (Build.VERSION.SDK_INT >= 23) {
            requestPermissions(new String[]{
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_CONTACTS
            }, REQ_PERMS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMS) {
            boolean allGranted = grantResults.length > 0;
            for (int r : grantResults) {
                if (r != PackageManager.PERMISSION_GRANTED) allGranted = false;
            }
            if (allGranted) {
                startListening();
            } else {
                Toast.makeText(this, "All permissions are required", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void startListening() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        // Device default language. Change to "ur-PK" or "en-US" if needed.
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your command");
        try {
            startActivityForResult(intent, REQ_SPEECH);
        } catch (Exception e) {
            Toast.makeText(this, "Speech recognition not available on this phone", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SPEECH && resultCode == RESULT_OK && data != null) {
            ArrayList<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (results != null && !results.isEmpty()) {
                String command = results.get(0);
                statusText.setText("You said: " + command);
                handleCommand(command);
            }
        }
    }

    private void handleCommand(String command) {
        String lower = command.toLowerCase(Locale.getDefault());

        boolean isCall = false;
        for (String w : CALL_WORDS) {
            if (lower.contains(w.toLowerCase(Locale.getDefault()))) {
                isCall = true;
                break;
            }
        }

        if (!isCall) {
            Toast.makeText(this, "Command not understood", Toast.LENGTH_LONG).show();
            return;
        }

        String name = extractName(lower);
        if (name.length() == 0) {
            Toast.makeText(this, "Contact name not found in command", Toast.LENGTH_LONG).show();
            return;
        }

        String number = findNumberByName(name);
        if (number == null) {
            Toast.makeText(this, "No contact found for: " + name, Toast.LENGTH_LONG).show();
            return;
        }

        makeCall(number);
    }

    private String extractName(String text) {
        String result = " " + text + " ";
        for (String filler : FILLER_WORDS) {
            result = result.replace(" " + filler.toLowerCase(Locale.getDefault()) + " ", " ");
        }
        return result.trim();
    }

    private String findNumberByName(String name) {
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                },
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                new String[]{"%" + name + "%"},
                null);
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(0);
            }
        } catch (Exception e) {
            // ignore and return null
        } finally {
            if (cursor != null) cursor.close();
        }
        return null;
    }

    private void makeCall(String number) {
        try {
            Intent callIntent = new Intent(Intent.ACTION_CALL);
            callIntent.setData(Uri.parse("tel:" + Uri.encode(number)));
            startActivity(callIntent);
        } catch (SecurityException e) {
            Toast.makeText(this, "Call permission denied", Toast.LENGTH_LONG).show();
        }
    }
      }
