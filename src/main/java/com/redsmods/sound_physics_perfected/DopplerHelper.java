package com.redsmods.sound_physics_perfected;

import com.redsmods.sound_physics_perfected.config.Config;
import com.redsmods.sound_physics_perfected.wrappers.RedTickableInstance;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

public final class DopplerHelper {
    public static final double TICKSECONDS = 1.0 / 20.0;
    public static final double MAXSPEED = 200.0; // in m/s
    public static final double MINDISTANCE = 1.0; // in m
    private static final int DEBUGTICKS = 5;
    private static final int SAMPLEWINDOW = 10; // in ticks

    private static Level lastLevel;
    private static long lastTick = Long.MIN_VALUE;
    private static Vec3 lastEye = Vec3.ZERO;
    private static Vec3 listenerVelocity = Vec3.ZERO;

    private static Level sampleLevel;
    private static final Map<String, EmitterSample> emitterSamples = new HashMap<>();

    private record EmitterSample(Vec3 pos, long tick) {}

    private static long debugTick = Long.MIN_VALUE;
    private static long debugShown = Long.MIN_VALUE;
    private static double debugBest = Double.POSITIVE_INFINITY;
    private static String debugLine;

    private DopplerHelper() {
    }

    public static Vec3 listenerVelocity() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.level == null) {
            reset();
            return Vec3.ZERO;
        }

        Level level = client.level;
        Player player = client.player;
        long now = level.getGameTime();
        Vec3 eye = player.getEyePosition();

        if (level != lastLevel || now < lastTick) {
            lastLevel = level;
            lastTick = now;
            lastEye = eye;
            listenerVelocity = Vec3.ZERO;
            return Vec3.ZERO;
        }

        long elapsedTicks = now - lastTick;
        if (elapsedTicks == 0) {
            return listenerVelocity;
        }

        if (elapsedTicks > 20) {
            lastTick = now;
            lastEye = eye;
            listenerVelocity = Vec3.ZERO;
            return listenerVelocity;
        }

        double ticks = now - lastTick;
        Vec3 instantVelocity = eye.subtract(lastEye).scale(20.0 / ticks);
        lastTick = now;
        lastEye = eye;

        double speed = instantVelocity.length();
        if (!Double.isFinite(speed) || speed > MAXSPEED) {
            instantVelocity = Vec3.ZERO;
        }

        listenerVelocity = listenerVelocity.scale(1.0 - smoothing()).add(instantVelocity.scale(smoothing()));
        return listenerVelocity;
    }

    public static double smoothing() {
        return smoothing(TICKSECONDS);
    }

    public static double smoothing(double dt) {
        double ms = Math.max(0, Config.getInstance().dopplerSmoothingMs);
        if (ms <= 0) return 1.0;
        return 1.0 - Math.exp(-dt / (ms / 1000.0));
    }

    // Non tickable emitters are silly to deal with
    public static Vec3 emitterSample(Identifier location, SoundSource source, Vec3 pos) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.level == null || pos == null) return Vec3.ZERO;

        Level level = client.level;
        long now = level.getGameTime();
        if (level != sampleLevel) {
            sampleLevel = level;
            emitterSamples.clear();
        }

        emitterSamples.values().removeIf(sample -> now - sample.tick() > SAMPLEWINDOW);
        String key = location + "#" + source;
        EmitterSample prev = emitterSamples.put(key, new EmitterSample(pos, now));
        if (prev == null) return Vec3.ZERO;

        long ticks = now - prev.tick();
        if (ticks <= 0 || ticks > SAMPLEWINDOW) return Vec3.ZERO;

        Vec3 velocity = pos.subtract(prev.pos()).scale(20.0 / ticks);
        double speed = velocity.length();
        if (!Double.isFinite(speed) || speed > MAXSPEED) return Vec3.ZERO;
        return velocity;
    }

    // Google was really useful for this function
    public static float factor(RedTickableInstance sound) {
        if (!Config.getInstance().doppler) return 1.0f;
        if (sound.isRelative() || sound.getWrapped().getSource() == SoundSource.MASTER) return 1.0f;
        return factor(sound.getEmitterVelocity(), sound.getOriginalPosition());
    }

    public static float factor(Vec3 emitterVelocity, Vec3 sourcePos) {
        Config config = Config.getInstance();
        if (!config.doppler) return 1.0f;

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.level == null) return 1.0f;
        if (emitterVelocity == null || sourcePos == null) return 1.0f;

        Vec3 toSource = sourcePos.subtract(client.player.getEyePosition());
        double distance = toSource.length();
        if (!Double.isFinite(distance) || distance < MINDISTANCE) return 1.0f;

        Vec3 direction = toSource.scale(1.0 / distance);
        double strength = Math.max(0.0, config.dopplerStrength);
        double vListener = listenerVelocity().dot(direction) * strength;
        double vSource = emitterVelocity.dot(direction) * strength;
        if (!Double.isFinite(vListener) || !Double.isFinite(vSource)) return 1.0f;

        double speed = Math.max(config.soundSpeed, 1.0);
        double numerator = Math.max(speed + vListener, speed * 0.05);
        double denominator = Math.max(speed + vSource, speed * 0.05);
        double shift = numerator / denominator;

        double semitones = Math.max(0.0, config.dopplerMaxSemitones);
        double min = Math.pow(2.0, -semitones / 12.0);
        double max = Math.pow(2.0, semitones / 12.0);
        return (float) Math.max(min, Math.min(max, shift));
    }

    public static void debug(RedTickableInstance sound) {
        if (!Config.getInstance().dopplerDebug) return;

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.level == null) return;

        long now = client.level.getGameTime();
        if (now != debugTick) {
            if (now < debugTick) {
                debugShown = Long.MIN_VALUE;
                debugLine = null;
            }
            if (debugLine != null && (debugShown == Long.MIN_VALUE || now - debugShown >= DEBUGTICKS)) {
                client.player.sendOverlayMessage(Component.literal(debugLine));
                debugShown = now;
            }
            debugLine = null;
            debugBest = Double.POSITIVE_INFINITY;
            debugTick = now;
        }

        if (sound.isRelative() || sound.getWrapped().getSource() == SoundSource.MASTER) return;

        Vec3 toSource = sound.getOriginalPosition().subtract(client.player.getEyePosition());
        double distance = toSource.length();
        if (!Double.isFinite(distance) || distance < MINDISTANCE) return;
        if (distance >= debugBest) return;

        Vec3 relative = sound.getEmitterVelocity().subtract(listenerVelocity());
        double radial = relative.dot(toSource.scale(1.0 / distance));

        debugBest = distance;
        debugLine = String.format("doppler vS %.2f vL %.2f vrel %.2f d %.1f f %.4f %s",
                sound.getEmitterVelocity().length(),
                listenerVelocity().length(),
                radial,
                distance,
                factor(sound),
                sound.getLocation());
    }

    private static void reset() {
        lastLevel = null;
        lastTick = Long.MIN_VALUE;
        lastEye = Vec3.ZERO;
        listenerVelocity = Vec3.ZERO;
    }
}
