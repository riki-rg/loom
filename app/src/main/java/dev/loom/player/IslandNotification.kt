package dev.loom.player

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Icon
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import dev.loom.R
import dev.loom.ui.ArtAccent

/**
 * The island as a real notification.
 *
 * An overlay window can never sit inside the notification shade — it floats above the screen, so
 * when the shade is pulled down the capsule is somewhere else entirely, and in landscape it only
 * borrowed the status-bar strip's position. A notification is the only surface that is *in* the
 * shade, survives the shade being opened, and collapses with the status bar in landscape.
 *
 * `shortcut:` this replaces the system's media layout with a custom RemoteViews row, so the
 * expanded, interactive panel stays the overlay. Notification actions cannot host a waveform or a
 * draggable seek bar; tapping the row opens the app on the player instead.
 */
class IslandNotification(
    private val ctx: Context,
    /** Live cover, read on every rebuild so the poster follows the song. */
    private val coverOf: () -> Bitmap? = { null },
) : MediaNotification.Provider {

    private companion object {
        /** Same channel Media3 would have created, so there is only ever one media channel. */
        const val CHANNEL_ID = "default_channel_id"
        val CHANNEL_NAME = R.string.app_name
        const val NOTIFICATION_ID = 1001
    }

    private var channelReady = false

    override fun createNotification(
        mediaSession: MediaSession,
        mediaButtons: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback,
    ): MediaNotification {
        ensureChannel()
        val player = mediaSession.player
        val meta = player.currentMediaItem?.mediaMetadata
        val playing = player.isPlaying
        val views = RemoteViews(ctx.packageName, R.layout.island_notification).apply {
            setImageViewBitmap(R.id.island_cover, coverBitmap())
            setTextViewText(R.id.island_title, meta?.title ?: ctx.getString(R.string.app_name))
            setTextViewText(R.id.island_artist, meta?.artist ?: "")
            setTextViewText(
                R.id.island_time,
                "${clock(player.currentPosition)} / ${clock(player.duration)}",
            )
            setProgressBar(
                R.id.island_progress,
                1000,
                (if (player.duration > 0) player.currentPosition * 1000 / player.duration else 0).toInt(),
                false,
            )
            setImageViewResource(
                R.id.island_play,
                if (playing) R.drawable.ic_pause else R.drawable.ic_play,
            )
            setContentDescription(
                R.id.island_play,
                ctx.getString(if (playing) R.string.pause else R.string.play),
            )
            setOnClickPendingIntent(R.id.island_prev, action(actionFactory, mediaSession, -1))
            setOnClickPendingIntent(R.id.island_play, action(actionFactory, mediaSession, 0))
            setOnClickPendingIntent(R.id.island_next, action(actionFactory, mediaSession, 1))
        }
        val tap = mediaSession.sessionActivity
        val builder = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_note)
            .setCustomContentView(views)
            // Taller variant for the expanded shade; the same layout, so it cannot drift.
            .setCustomBigContentView(views)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setContentIntent(tap)
            // Ongoing while playing so it cannot be swiped away mid-song; a paused row must be
            // dismissable, or it would sit in the shade forever.
            .setOngoing(playing)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
        return MediaNotification(NOTIFICATION_ID, builder.build())
    }

    internal fun channelIdForTest(): String {
        ensureChannel()
        return CHANNEL_ID
    }

    /**
     * Builds the shade row without a live MediaSession, so the content can be checked directly.
     * `shortcut:` mirrors [createNotification] rather than calling it; a MediaSession needs a real
     * player, which a JVM test cannot host.
     */
    internal fun buildForTest(title: String, artist: String, playing: Boolean): Notification {
        ensureChannel()
        val views = RemoteViews(ctx.packageName, R.layout.island_notification).apply {
            setTextViewText(R.id.island_title, title)
            setTextViewText(R.id.island_artist, artist)
        }
        return NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_note)
            .setCustomContentView(views)
            .setCustomBigContentView(views)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setOngoing(playing)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .build()
    }

    /** No custom commands of its own: every button maps to a standard player command. */
    override fun handleCustomCommand(
        session: MediaSession,
        action: String,
        extras: android.os.Bundle,
    ): Boolean = false

    private fun action(
        factory: MediaNotification.ActionFactory,
        session: MediaSession,
        which: Int,
    ): PendingIntent {
        val player = session.player
        // The factory takes the Player.COMMAND_* id as a Long.
        val command = when (which) {
            -1 -> androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
            1 -> androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
            else -> androidx.media3.common.Player.COMMAND_PLAY_PAUSE
        }.toLong()
        return factory.createMediaActionPendingIntent(session, command)
    }

    /**
     * The poster, cropped square and faded towards the card colour so the white text keeps its
     * contrast — the notification draws its own text, so the artwork cannot be trusted raw.
     */
    private fun coverBitmap(): Bitmap {
        val size = 256
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val cover = coverOf()
        if (cover != null) {
            val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(rect, 24f, 24f, Path.Direction.CW) })
            val scale = maxOf(size / cover.width.toFloat(), size / cover.height.toFloat())
            val dw = cover.width * scale
            val dh = cover.height * scale
            canvas.drawBitmap(
                cover,
                null,
                RectF((size - dw) / 2f, (size - dh) / 2f, (size + dw) / 2f, (size + dh) / 2f),
                paint,
            )
            val card = ArtAccent.pick(cover) ?: Color.rgb(28, 28, 34)
            paint.color = Color.argb(120, Color.red(card), Color.green(card), Color.blue(card))
            canvas.drawRect(rect, paint)
            canvas.restore()
        } else {
            paint.color = Color.rgb(28, 28, 34)
            canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), 24f, 24f, paint)
        }
        return out
    }

    private fun clock(ms: Long): String {
        if (ms <= 0) return "0:00"
        val s = ms / 1000
        return String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60)
    }

    private fun ensureChannel() {
        if (channelReady) return
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val mgr = ctx.getSystemService(android.app.NotificationManager::class.java)
            if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                mgr.createNotificationChannel(
                    android.app.NotificationChannel(
                        CHANNEL_ID,
                        ctx.getString(CHANNEL_NAME),
                        android.app.NotificationManager.IMPORTANCE_LOW,
                    ).apply {
                        setShowBadge(false)
                        description = ctx.getString(R.string.app_name)
                    },
                )
            }
        }
        channelReady = true
    }
}
