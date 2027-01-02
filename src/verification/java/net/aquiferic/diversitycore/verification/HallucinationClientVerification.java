package net.aquiferic.diversitycore.verification;

import com.mojang.blaze3d.audio.Channel;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;
import javax.sound.sampled.AudioFormat;
import net.aquiferic.diversitycore.client.HallucinationAudio;
import net.aquiferic.diversitycore.client.HallucinationFilter.Mix;
import net.aquiferic.diversitycore.client.HallucinationReverb;
import net.aquiferic.diversitycore.registry.ModMobEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;

@EventBusSubscriber(modid = "diversitycore_verification", value = Dist.CLIENT)
public final class HallucinationClientVerification {
    private static long deadline;
    private static int phase;
    private static int ticks;
    private static volatile boolean played;
    private static volatile int error;
    private static SilentMusic before;
    private static SilentMusic during;

    // Use the game's music event and stereo streaming pool, supplying only silent PCM.
    private static final class SilentMusic extends AbstractSoundInstance {
        volatile boolean started;
        int sourceId;
        float observedPitch;

        SilentMusic() {
            super(SoundEvents.MUSIC_GAME.value(), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            relative = true;
            attenuation = Attenuation.NONE;
        }

        @Override
        public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound sound, boolean looping) {
            return CompletableFuture.completedFuture(new AudioStream() {
                public AudioFormat getFormat() { return new AudioFormat(48000, 16, 2, true, false); }
                public ByteBuffer read(int size) { return ByteBuffer.allocateDirect(size); }
                public void close() {}
            });
        }
    }

    @SubscribeEvent
    public static void music(PlayStreamingSourceEvent event) {
        if (!(event.getSound() instanceof SilentMusic music)) return;
        // Inspect the actual OpenAL pitch on the sound thread, including the stream already in progress.
        try {
            var field = Channel.class.getDeclaredField("source");
            field.setAccessible(true);
            music.sourceId = field.getInt(event.getChannel());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot inspect music channel", e);
        }
        if (music == during) {
            before.observedPitch = AL10.alGetSourcef(before.sourceId, AL10.AL_PITCH);
            during.observedPitch = AL10.alGetSourcef(during.sourceId, AL10.AL_PITCH);
        }
        int result = AL10.alGetError();
        if (result != AL10.AL_NO_ERROR) error = result;
        music.started = true;
    }

    @SubscribeEvent
    public static void sound(PlaySoundSourceEvent event) {
        if (!Boolean.getBoolean("diversitycore.verifyHallucination") || HallucinationAudio.current() == Mix.DRY) return;
        if (!event.getSound().getIdentifier().equals(SoundEvents.UI_BUTTON_CLICK.value().location())) return;
        int result = AL10.alGetError();
        if (result != AL10.AL_NO_ERROR) error = result;
        played = AL.getCapabilities().ALC_EXT_EFX;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("diversitycore.verifyHallucination")) return;
        var client = Minecraft.getInstance();
        if (!client.isGameLoadFinished()) return;
        if (deadline == 0) {
            deadline = System.nanoTime() + java.time.Duration.ofSeconds(90).toNanos();
            var settings = new LevelSettings("Audio verification", GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT,
                true, WorldDataConfiguration.DEFAULT);
            client.createWorldOpenFlows().createFreshLevel("audio-" + System.currentTimeMillis(), settings,
                WorldOptions.testWorldWithRandomSeed(), WorldPresets::createTestWorldDimensions, new TitleScreen());
            return;
        }
        if (System.nanoTime() > deadline) throw new AssertionError("Audio check timed out in phase " + phase);
        var server = client.getSingleplayerServer();
        if (server == null || client.player == null || client.gui.screen() != null) return;
        var mix = HallucinationAudio.current();
        switch (phase) {
            case 0 -> {
                if (mix != Mix.DRY) throw new AssertionError("Expected dry mix on join");
                if (before == null) {
                    before = new SilentMusic();
                    client.getSoundManager().play(before);
                    return;
                }
                if (!before.started) return;
                server.execute(() -> server.getPlayerList().getPlayers().getFirst()
                    .addEffect(new MobEffectInstance(ModMobEffects.HALLUCINATION, 600, 1)));
                phase++;
            }
            case 1 -> {
                if (mix == Mix.DRY || ++ticks < 45 || Math.abs(mix.speed() - 1) < 0.01F) return;
                if (mix.gain() >= 0.95F || mix.highFrequencyGain() > 0.3F) throw new AssertionError("Weak mix " + mix);
                if (!HallucinationReverb.allocated() || !client.getSoundManager().isActive(before)) {
                    throw new AssertionError("No reverb during ongoing music");
                }
                during = new SilentMusic();
                client.getSoundManager().play(during);
                client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                phase++;
            }
            case 2 -> {
                if (!played || !during.started) return;
                if (error != AL10.AL_NO_ERROR) throw new AssertionError("OpenAL error " + error);
                System.out.println("Music pitch: ongoing=" + before.observedPitch + " new=" + during.observedPitch);
                if (Math.abs(before.observedPitch - 1) < 0.004F || Math.abs(during.observedPitch - 1) < 0.004F
                        || Math.abs(before.observedPitch - during.observedPitch) > 0.006F) {
                    throw new AssertionError("Missing or inconsistent tape pitch on music channels");
                }
                server.execute(() -> server.getPlayerList().getPlayers().getFirst().removeEffect(ModMobEffects.HALLUCINATION));
                ticks = 0;
                phase++;
            }
            case 3 -> {
                if (client.player.hasEffect(ModMobEffects.HALLUCINATION)) return;
                if (++ticks == 10 && mix == Mix.DRY) throw new AssertionError("Abrupt audio cutoff");
                if (ticks < 45) return;
                if (mix != Mix.DRY || HallucinationReverb.allocated()) throw new AssertionError("Residual effect after clear " + mix);
                if (!client.getSoundManager().isActive(before) || !client.getSoundManager().isActive(during)) {
                    throw new AssertionError("Music interrupted by effect");
                }
                client.getSoundManager().stop(before);
                client.getSoundManager().stop(during);
                System.out.println("Hallucination client passed: static sound, ongoing and new music streams, reverb and fade-out");
                phase++;
                client.stop();
            }
        }
    }
}
