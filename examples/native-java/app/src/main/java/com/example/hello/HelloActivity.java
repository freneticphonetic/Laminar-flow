package com.example.hello;
import android.app.Activity;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Button;
import android.graphics.Color;
public class HelloActivity extends Activity {
  private int count;
  @Override public void onCreate(Bundle state) {
    super.onCreate(state);
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(32, 64, 32, 32);
    root.setBackgroundColor(Color.rgb(24,19,32));
    TextView title = new TextView(this);
    title.setText("Hello Workshop");
    title.setTextSize(30);
    title.setTextColor(Color.rgb(192,132,252));
    root.addView(title);
    TextView counter = new TextView(this);
    counter.setText("0 taps"); counter.setTextColor(Color.WHITE); counter.setTextSize(20);
    root.addView(counter);
    Button button = new Button(this);
    button.setText("Tap me");
    button.setOnClickListener(new android.view.View.OnClickListener() { public void onClick(android.view.View v) { counter.setText((++count) + " taps"); } });
    root.addView(button);
    setContentView(root);
  }
}
