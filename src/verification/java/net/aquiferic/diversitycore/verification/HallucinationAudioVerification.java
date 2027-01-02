package net.aquiferic.diversitycore.verification;

import static org.lwjgl.openal.AL10.*;
import static org.lwjgl.openal.AL11.AL_SAMPLE_OFFSET;
import static org.lwjgl.openal.ALC10.*;
import static org.lwjgl.openal.SOFTLoopback.*;

import net.aquiferic.diversitycore.client.HallucinationFilter;
import net.aquiferic.diversitycore.client.HallucinationFilter.Mix;
import net.aquiferic.diversitycore.client.HallucinationReverb;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.ALC;

/** Render two test frequencies to memory. No playback device or Minecraft world is needed. */
public final class HallucinationAudioVerification {
    private static final int RATE = 48000;
    private static final int SAMPLES = 4096;
    private static final int LOW = 375, HIGH = 6000;

    public static void main(String[] args) {
        long device = alcLoopbackOpenDeviceSOFT((String) null);
        if (device == 0) throw new AssertionError("OpenAL Soft loopback unavailable");
        var caps = ALC.createCapabilities(device);
        long context = alcCreateContext(device, new int[] {
            ALC_FREQUENCY, RATE, ALC_FORMAT_CHANNELS_SOFT, ALC_MONO_SOFT, ALC_FORMAT_TYPE_SOFT, ALC_FLOAT_SOFT, 0
        });
        if (context == 0 || !alcMakeContextCurrent(context)) throw new AssertionError("Could not create loopback context");
        try {
            AL.createCapabilities(caps);
            verify(device, 1);
            verify(device, 2);
        } finally {
            alcMakeContextCurrent(0);
            alcDestroyContext(context);
            alcCloseDevice(device);
        }
    }

    private static void verify(long device, int channels) {
        short[] samples = new short[SAMPLES * channels];
        for (int i = 0; i < SAMPLES; i++) {
            double t = Math.TAU * i / RATE;
            short sample = (short) (6000 * (Math.sin(LOW * t) + Math.sin(HIGH * t)));
            samples[i * channels] = sample;
            if (channels == 2) samples[i * channels + 1] = sample;
        }
        int source = alGenSources();
        int buffer = alGenBuffers();
        alBufferData(buffer, channels == 1 ? AL_FORMAT_MONO16 : AL_FORMAT_STEREO16, samples, RATE);
        alSourcei(source, AL_BUFFER, buffer);
        alSourcei(source, AL_LOOPING, AL_TRUE);
        alSourcef(source, AL_GAIN, 0.6F);
        alSourcePlay(source);
        var dry = render(device, source);
        var filter = new HallucinationFilter(source);
        filter.apply(Mix.of(1, 0, Math.PI / 4));
        var muffled = render(device, source);
        filter.apply(Mix.of(1, 0, Math.PI * 7 / 4));
        var swell = render(device, source);
        filter.apply(Mix.of(1, 0.75F, Math.PI / 4));
        var strong = render(device, source);
        alSourcef(source, AL_GAIN, filter.volume(0.3F));
        filter.release();
        HallucinationReverb.releaseIfIdle();
        var restored = render(device, source);
        verifySpeed(device, source);
        verifyTail(device, source, buffer);
        alDeleteSources(source);
        alDeleteBuffers(buffer);
        System.out.println("Audio loopback (" + channels + " ch, 375 Hz, 6000 Hz): dry=" + dry + " muffled=" + muffled
            + " swell=" + swell + " strong=" + strong + " restored at half volume=" + restored);
        if (alGetError() != AL_NO_ERROR || dry.low < 0.05 || dry.high < 0.05
            || muffled.high / dry.high > 0.35 * muffled.low / dry.low
            || swell.low < muffled.low * 1.4 || swell.low > dry.low || swell.high >= dry.high
            || strong.high >= muffled.high || strong.low >= muffled.low
            || Math.abs(restored.low / dry.low - 0.5) > 0.01 || Math.abs(restored.high / dry.high - 0.5) > 0.01) {
            throw new AssertionError("Unexpected hallucination mix or failed recovery");
        }
        double totalSpeed = 0;
        for (int tick = 0; tick < 160; tick++) {
            var mix = Mix.of(1, 0, Math.TAU * tick / 160);
            totalSpeed += mix.speed();
            if (mix.gain() <= 0 || mix.gain() > 1 || mix.highFrequencyGain() <= 0 || mix.highFrequencyGain() > 1
                    || Math.abs(mix.speed() - 1) > 0.0181 || Mix.of(0, 1, tick) != Mix.DRY) {
                throw new AssertionError("Invalid mix at tick " + tick);
            }
        }
        if (Math.abs(totalSpeed / 160 - 1) > 1e-6) throw new AssertionError("Playback speed drifts over time");
    }

    private record Levels(double low, double high) {}

    private static void verifySpeed(long device, int source) {
        alSourcef(source, AL_PITCH, 0.85F);
        var filter = new HallucinationFilter(source);
        var fast = Mix.of(1, 0, Math.PI / 4);
        var slow = Mix.of(1, 0, Math.PI * 3 / 4);
        filter.apply(fast);
        double high = playbackSpeed(device, source) / 0.85;
        filter.apply(slow);
        double low = playbackSpeed(device, source) / 0.85;
        if (high < 1.005 || low > 0.995 || Math.abs(high - fast.speed()) > 0.001
                || Math.abs(low - slow.speed()) > 0.001) throw new AssertionError("Incorrect tape speed " + high + ", " + low);
        alSourcef(source, AL_PITCH, filter.pitch(1.2F));
        filter.apply(fast);
        if (Math.abs(playbackSpeed(device, source) - 1.2 * fast.speed()) > 0.001) throw new AssertionError("Lost pitch update");
        filter.release();
        HallucinationReverb.releaseIfIdle();
        if (Math.abs(playbackSpeed(device, source) - 1.2) > 0.001) throw new AssertionError("Pitch not restored");
        System.out.println("Tape speed measured: slow=" + low + " fast=" + high + " restored=" + alGetSourcef(source, AL_PITCH));
        alSourcef(source, AL_PITCH, 1);
    }

    private static double playbackSpeed(long device, int source) {
        float[] frames = new float[SAMPLES / 2];
        alcRenderSamplesSOFT(device, frames, frames.length);
        int start = alGetSourcei(source, AL_SAMPLE_OFFSET);
        alcRenderSamplesSOFT(device, frames, frames.length);
        int advanced = Math.floorMod(alGetSourcei(source, AL_SAMPLE_OFFSET) - start, SAMPLES);
        return (double) advanced / frames.length;
    }

    private static void verifyTail(long device, int source, int buffer) {
        int second = alGenSources();
        alSourcei(second, AL_BUFFER, buffer);
        var first = new HallucinationFilter(source);
        var other = new HallucinationFilter(second);
        var mix = Mix.of(1, 0, Math.PI * 7 / 4);
        first.apply(mix);
        other.apply(mix);
        other.release();
        alDeleteSources(second);
        HallucinationReverb.releaseIfIdle();
        if (!HallucinationReverb.allocated()) throw new AssertionError("Released shared slot too early");
        for (int i = 0; i < 5; i++) render(device, source);
        alSourceStop(source);
        first.release();
        float[] frames = new float[SAMPLES];
        alcRenderSamplesSOFT(device, frames, frames.length);
        double energy = 0;
        // Skip the mixer's small output delay so the direct signal cannot pass as a tail.
        for (int i = 512; i < frames.length; i++) energy += frames[i] * frames[i];
        double tail = Math.sqrt(energy / (frames.length - 512));
        for (int i = 0; i < 12; i++) alcRenderSamplesSOFT(device, frames, frames.length);
        double late = 0;
        for (float frame : frames) late += frame * frame;
        late = Math.sqrt(late / frames.length);
        HallucinationReverb.releaseIfIdle();
        System.out.println("Reverb loopback: early RMS=" + tail + ", after one second=" + late);
        if (tail < 0.00001 || tail > 0.01 || late > 0.01 * tail || HallucinationReverb.allocated()) {
            throw new AssertionError("Missing, excessive or lingering reverb");
        }
    }

    private static Levels render(long device, int source) {
        var data = new float[SAMPLES];
        // Let the mixer finish interpolating the previous gain and filter change.
        alcRenderSamplesSOFT(device, data, SAMPLES);
        alcRenderSamplesSOFT(device, data, SAMPLES);
        double speed = alGetSourcef(source, AL_PITCH);
        return new Levels(amplitude(data, LOW * speed), amplitude(data, HIGH * speed));
    }

    private static double amplitude(float[] data, double frequency) {
        double sin = 0, cos = 0;
        for (int i = 0; i < data.length; i++) {
            double phase = Math.TAU * frequency * i / RATE;
            sin += data[i] * Math.sin(phase);
            cos += data[i] * Math.cos(phase);
        }
        return 2 * Math.hypot(sin, cos) / data.length;
    }
}
