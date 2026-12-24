package pro.luyc.sayitkb

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** 通知欄「快速設定」裡的 Say It Out 泡泡磚：點一下開／關泡泡。 */
class BubbleTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        // 經過前景的跳板畫面再啟動，Android 才允許泡泡使用麥克風
        val i = Intent(this, BubbleLauncherActivity::class.java)
            .setAction(BubbleLauncherActivity.ACTION_TOGGLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE)
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(i)
        }
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        tile.state = if (BubbleService.running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Say It Out 泡泡"
        tile.updateTile()
    }

    companion object {
        /** 泡泡開關後通知磚更新顯示。 */
        fun refresh(context: Context) {
            runCatching {
                requestListeningState(context, ComponentName(context, BubbleTileService::class.java))
            }
        }
    }
}
