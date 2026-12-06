package com.redsmods.sound_physics_perfected;

import com.redsmods.sound_physics_perfected.config.Config;
import com.redsmods.sound_physics_perfected.wrappers.RedTickableInstance;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class DopplerHelper {
    public static final double TICKSECONDS = 1.0 / 20.0;
    public static final double MAXSPEED = 200.0; // in m/s
    public static final double MINDISTANCE = 1.0; // in m
    private static final int DEBUGTICKS = 5;

    private static Level lastLevel;
    private static long lastTick = Long.MIN_VALUE;
    private static Vec3 lastEye = Vec3.ZERO;
    private static Vec3 listenerVelocity = Vec3.ZERO;

    private static long debugTick = Long.MIN_VALUE;
    private static double debugBest = Double.NEGATIVE_INFINITY;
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

        if (now == lastTick) {
            return listenerVelocity;
        }

        if (now - lastTick > 20) {
            lastTick = now;
            lastEye = eye;
            listenerVelocity = Vec3.ZERO;
            return Vec3.ZERO;
        }

        double ticks = now - lastTick;
        Vec3 instantVelocity = eye.subtract(lastEye).scale(20.0 / ticks);
        lastTick = now;
        lastEye = eye;
        // SHIIIIIIIIT
        if (instantVelocity.length() > MAXSPEED) {
            instantVelocity = Vec3.ZERO;
        }

        listenerVelocity = listenerVelocity.scale(1.0 - smoothing()).add(instantVelocity.scale(smoothing()));
        return listenerVelocity;
    }

    public static double smoothing() {
        return 1.0 - Math.exp(-TICKSECONDS / (Config.getInstance().dopplerSmoothingMs / 1000.0));
    }
    // google was real useful for this one
    public static float factor(RedTickableInstance sound) {
        Config config = Config.getInstance();
        if (!config.doppler) return 1.0f;

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.level == null) return 1.0f;
        if (sound.isRelative() || sound.getSource() == SoundSource.MASTER) return 1.0f;

        Vec3 toSource = sound.getOriginalPosition().subtract(client.player.getEyePosition());
        double distance = toSource.length();
        if (!Double.isFinite(distance) || distance < MINDISTANCE) return 1.0f;

        Vec3 relative = sound.getEmitterVelocity().subtract(listenerVelocity());
        double radial = relative.dot(toSource.scale(1.0 / distance)) * config.dopplerStrength;

        double speed = Math.max(config.soundSpeed, 1.0);
        double denominator = Math.max(speed + radial, speed * 0.05);
        double shift = speed / denominator;

        double min = Math.pow(2.0, -config.dopplerMaxSemitones / 12.0);
        double max = Math.pow(2.0, config.dopplerMaxSemitones / 12.0);
        return (float) Math.max(min, Math.min(max, shift));
    }

    public static void debug(RedTickableInstance sound) {
        if (!Config.getInstance().dopplerDebug) return;

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.level == null) return;

        long now = client.level.getGameTime();
        if (now != debugTick) {
            if (debugLine != null && now % DEBUGTICKS == 0) {
                client.player.displayClientMessage(Component.literal(debugLine), true);
            }
            debugLine = null;
            debugBest = Double.NEGATIVE_INFINITY;
            debugTick = now;
        }

        Vec3 toSource = sound.getOriginalPosition().subtract(client.player.getEyePosition());
        double distance = toSource.length();
        if (distance < 0.5) return;

        Vec3 relative = sound.getEmitterVelocity().subtract(listenerVelocity());
        double radial = relative.dot(toSource.scale(1.0 / distance));
        if (Math.abs(radial) < Math.abs(debugBest)) return;

        debugBest = radial;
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
