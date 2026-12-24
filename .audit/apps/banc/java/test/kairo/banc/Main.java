package test.kairo.banc;
import android.app.*; import android.content.*; import android.os.*; import android.content.pm.*; import android.appwidget.*; import java.util.*;
public class Main extends Activity {
  protected void onCreate(Bundle b){ super.onCreate(b); android.widget.TextView t=new android.widget.TextView(this); t.setText("BANC OUVERT"); t.setTextSize(30); setContentView(t); act(getIntent()); }
  protected void onNewIntent(Intent i){ super.onNewIntent(i); act(i); }
  void act(Intent i){ String d=i.getStringExtra("do"); if(d==null)return;
    NotificationManager nm=getSystemService(NotificationManager.class);
    if(d.equals("notify")){ nm.createNotificationChannel(new NotificationChannel("c","c",3));
      for(int k=1;k<=i.getIntExtra("n",3);k++) nm.notify(k,new Notification.Builder(this,"c").setSmallIcon(R.drawable.ic).setContentTitle("Titre test "+k).setContentText("Texte "+k).build()); }
    if(d.equals("cancel")) nm.cancelAll();
    if(d.equals("pinshortcut")) getSystemService(ShortcutManager.class).requestPinShortcut(new ShortcutInfo.Builder(this,"p1").setShortLabel("Epingle").setIcon(android.graphics.drawable.Icon.createWithResource(this,R.drawable.ic)).setIntent(new Intent(this,Main.class).setAction("x")).build(),null);
    if(d.equals("pinwidget")) AppWidgetManager.getInstance(this).requestPinAppWidget(new ComponentName(this,Wid.class),null,null);
  }
}
