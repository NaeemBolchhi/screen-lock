package nb.screenlock.universal;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** Invisible home screen widget: tap its area to lock. */
public class W extends AppWidgetProvider {
    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        Intent open = new Intent(context, M.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.w);
        views.setOnClickPendingIntent(R.id.w,
                PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE));
        manager.updateAppWidget(ids, views);
    }
}
