package com.example.worlddomination.platform.audio;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.SoundPool;

import com.badlogic.gdx.Files.FileType;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.badlogic.gdx.backends.android.AndroidFileHandle;
import com.badlogic.gdx.backends.android.DefaultAndroidAudio;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.GdxRuntimeException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Android-only finite repeats for all effects, sharing one active SoundPool.
 * DefaultAndroidAudio still owns an idle private pool; its dispose releases it. */
public final class SourceAndroidAudio extends DefaultAndroidAudio implements SourceAndroidSound.Driver {
    private static final Executor POOL_RELEASES = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "wd2-soundpool-release");
        thread.setDaemon(true);
        return thread;
    });

    private final Executor poolReleases;
    private final SoundPool effectsPool;
    private final Map<Integer, SourceAndroidSound> samples = new HashMap<>();
    private final Object poolLock = new Object();
    private boolean poolPaused;
    private long pauseStarted;
    private long pausedNanos;
    private boolean disposed;

    public SourceAndroidAudio(Context context, AndroidApplicationConfiguration config) {
        this(context, config, POOL_RELEASES);
    }

    SourceAndroidAudio(Context context, AndroidApplicationConfiguration config, Executor poolReleases) {
        super(context, config);
        this.poolReleases = poolReleases;
        AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        effectsPool = new SoundPool.Builder().setAudioAttributes(attributes)
                .setMaxStreams(config.maxSimultaneousSounds).build();
        effectsPool.setOnLoadCompleteListener((pool, sampleId, status) -> {
            SourceAndroidSound sound;
            synchronized (poolLock) { sound = disposed ? null : samples.get(sampleId); }
            if (sound != null) {
                if (status == 0) sound.loaded();
                else sound.loadFailed();
            }
        });
    }

    @Override public Sound newSound(FileHandle file) {
        synchronized (poolLock) {
            if (disposed) throw new IllegalStateException("Audio has been disposed");
            int sampleId;
            if (file.type() == FileType.Internal) {
                if (!(file instanceof AndroidFileHandle)) {
                    throw new GdxRuntimeException("Internal sound needs AndroidFileHandle: " + file);
                }
                try (AssetFileDescriptor descriptor =
                             ((AndroidFileHandle) file).getAssetFileDescriptor()) {
                    sampleId = effectsPool.load(descriptor, 1);
                } catch (IOException exception) {
                    throw new GdxRuntimeException("Could not load sound: " + file, exception);
                }
            } else {
                sampleId = effectsPool.load(file.file().getPath(), 1);
            }
            if (sampleId == 0) throw new GdxRuntimeException("Could not load sound: " + file);
            // MPEG at the minimum supported 8 kbit/s is at most one millisecond
            // per encoded byte, plus padding. Double for SoundPool's .5 pitch.
            long onePlayBound = saturatingAdd(saturatingMultiply(file.length(), 2_000_000L),
                    2_000_000_000L);
            SourceAndroidSound sound = new SourceAndroidSound(this, sampleId, onePlayBound);
            samples.put(sampleId, sound);
            return sound;
        }
    }

    @Override public int play(int sampleId, float left, float right, int repeats, float pitch) {
        synchronized (poolLock) {
            if (disposed) return 0;
            if (poolPaused) return -1;
            return effectsPool.play(sampleId, left, right, repeats == 0 ? 1 : 2,
                    repeats, pitch);
        }
    }
    @Override public void stop(int streamId) {
        synchronized (poolLock) {
            if (!disposed) effectsPool.stop(streamId);
        }
    }
    @Override public void pause(int streamId) {
        synchronized (poolLock) {
            if (!disposed) effectsPool.pause(streamId);
        }
    }
    @Override public boolean resume(int streamId) {
        synchronized (poolLock) {
            if (disposed || poolPaused) return false;
            effectsPool.resume(streamId);
            return true;
        }
    }
    @Override public void pauseAll() {
        synchronized (poolLock) {
            if (disposed || poolPaused) return;
            poolPaused = true;
            pauseStarted = System.nanoTime();
            effectsPool.autoPause();
        }
    }
    @Override public void resumeAll() {
        ArrayList<SourceAndroidSound> owned;
        synchronized (poolLock) {
            if (disposed || !poolPaused) return;
            effectsPool.autoResume();
            pausedNanos = saturatingAdd(pausedNanos, System.nanoTime() - pauseStarted);
            poolPaused = false;
            owned = new ArrayList<>(samples.values());
        }
        for (SourceAndroidSound sound : owned) sound.poolResumed();
    }
    @Override public long activeNowNanos() {
        synchronized (poolLock) {
            return (poolPaused ? pauseStarted : System.nanoTime()) - pausedNanos;
        }
    }
    private static long saturatingMultiply(long first, long second) {
        return first > Long.MAX_VALUE / second ? Long.MAX_VALUE : first * second;
    }
    private static long saturatingAdd(long first, long second) {
        return first > Long.MAX_VALUE - second ? Long.MAX_VALUE : first + second;
    }
    @Override public void setRate(int streamId, float pitch) {
        synchronized (poolLock) {
            if (!disposed) effectsPool.setRate(streamId, pitch);
        }
    }
    @Override public void setVolume(int streamId, float left, float right) {
        synchronized (poolLock) {
            if (!disposed) effectsPool.setVolume(streamId, left, right);
        }
    }
    @Override public void setLoop(int streamId, int repeats) {
        synchronized (poolLock) {
            if (!disposed) effectsPool.setLoop(streamId, repeats);
        }
    }
    @Override public void unload(int sampleId) {
        synchronized (poolLock) {
            if (!disposed && samples.remove(sampleId) != null) effectsPool.unload(sampleId);
        }
    }

    @Override public void pause() {
        pauseAll();
        synchronized (poolLock) {
            if (!disposed) super.pause();
        }
    }
    @Override public void resume() {
        synchronized (poolLock) {
            if (disposed) return;
            super.resume();
        }
        resumeAll();
    }
    @Override public void dispose() {
        ArrayList<SourceAndroidSound> owned;
        synchronized (poolLock) {
            if (disposed) return;
            disposed = true;
            if (!poolPaused) effectsPool.autoPause();
            owned = new ArrayList<>(samples.values());
            samples.clear();
        }
        // The closed flag also rejects callbacks already dispatched by Android.
        effectsPool.setOnLoadCompleteListener(null);
        // Never take a sound monitor while holding the pool lock.
        for (SourceAndroidSound sound : owned) sound.dispose();
        try {
            // A loaded pool may wait for native decoder shutdown. The task owns
            // only that retired pool, after all Java entry points are closed.
            poolReleases.execute(effectsPool::release);
        } finally {
            super.dispose();
        }
    }
}
