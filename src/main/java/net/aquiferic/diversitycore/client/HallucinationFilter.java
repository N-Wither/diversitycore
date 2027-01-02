package net.aquiferic.diversitycore.client;

import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.EXTEfx;

/** One filter per affected OpenAL source. All native calls run with the channel's context current. */
public final class HallucinationFilter {
    public record Mix(float gain, float highFrequencyGain, float reverbGain, float speed) {
        public static final Mix DRY = new Mix(1.0F, 1.0F, 0.0F, 1.0F);

        public static Mix of(float strength, float boost, double phase) {
            if (strength <= 0) return DRY;
            // Two unequal swells per visual cycle. The quieter part is also the most muffled.
            double pulse = 0.5 + 0.37 * Math.sin(2 * phase) + 0.13 * Math.sin(phase);
            float gain = (float) (1 - strength * (0.10 + 0.45 * pulse + 0.11 * boost));
            double trebleDb = strength * (12 + 15 * pulse + 7 * boost);
            // Slow tape wow with a much smaller flutter. The mean speed over a cycle is 1.
            double drift = 0.72 * Math.sin(2 * phase + 0.4 * Math.sin(phase))
                + 0.21 * Math.sin(5 * phase + 0.7) + 0.07 * Math.sin(11 * phase);
            float speed = (float) (1 + strength * (0.018 + 0.008 * boost) * drift);
            return new Mix(gain, (float) Math.pow(10, -trebleDb / 20), strength * (0.22F + 0.08F * boost), speed);
        }
    }

    private final int source;
    private final int filter;
    private final boolean reverb;
    private Mix applied = Mix.DRY;
    private float baseVolume;
    private float basePitch;

    public HallucinationFilter(int source) {
        this.source = source;
        basePitch = AL10.alGetSourcef(source, AL10.AL_PITCH);
        filter = createLowPass();
        reverb = filter != 0 && HallucinationReverb.connect();
        if (filter == 0) baseVolume = AL10.alGetSourcef(source, AL10.AL_GAIN);
    }

    private static int createLowPass() {
        if (!AL.getCapabilities().ALC_EXT_EFX) return 0;
        int id = EXTEfx.alGenFilters();
        if (id != 0) {
            EXTEfx.alFilteri(id, EXTEfx.AL_FILTER_TYPE, EXTEfx.AL_FILTER_LOWPASS);
            if (EXTEfx.alGetFilteri(id, EXTEfx.AL_FILTER_TYPE) == EXTEfx.AL_FILTER_LOWPASS) return id;
            EXTEfx.alDeleteFilters(id);
        }
        // Filter allocation can fail on a backend with limited EFX support.
        AL10.alGetError();
        return 0;
    }

    public void apply(Mix mix) {
        if (mix == applied) return;
        applied = mix;
        AL10.alSourcef(source, AL10.AL_PITCH, basePitch * mix.speed());
        if (filter == 0) {
            AL10.alSourcef(source, AL10.AL_GAIN, baseVolume * mix.gain());
            return;
        }
        EXTEfx.alFilterf(filter, EXTEfx.AL_LOWPASS_GAIN, mix.gain());
        EXTEfx.alFilterf(filter, EXTEfx.AL_LOWPASS_GAINHF, mix.highFrequencyGain());
        // EFX copies filter parameters into the source on assignment.
        AL10.alSourcei(source, EXTEfx.AL_DIRECT_FILTER, filter);
        if (reverb) HallucinationReverb.apply(source, filter, mix.reverbGain());
    }

    /** Track pitch changes from moving and tickable sounds without compounding the modulation. */
    public float pitch(float original) {
        basePitch = original;
        return original * applied.speed();
    }

    /** Only the non-EFX fallback needs to follow vanilla's changes to source gain. */
    public float volume(float original) {
        if (filter != 0) return original;
        baseVolume = original;
        return original * applied.gain();
    }

    public void release() {
        AL10.alSourcef(source, AL10.AL_PITCH, basePitch);
        if (reverb) HallucinationReverb.disconnect(source);
        if (filter == 0) {
            AL10.alSourcef(source, AL10.AL_GAIN, baseVolume);
        } else {
            AL10.alSourcei(source, EXTEfx.AL_DIRECT_FILTER, EXTEfx.AL_FILTER_NULL);
            EXTEfx.alDeleteFilters(filter);
        }
    }
}
