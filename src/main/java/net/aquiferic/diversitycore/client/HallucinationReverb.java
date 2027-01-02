package net.aquiferic.diversitycore.client;

import static org.lwjgl.openal.EXTEfx.*;

import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.openal.ALC10;

/** Shared by static and streaming sources in the game's OpenAL context. */
public final class HallucinationReverb {
    private HallucinationReverb() {}

    // Zero until needed, negative when this device cannot supply an auxiliary send.
    private static volatile int slot;
    private static int send;
    private static int users;
    private static float gain;

    private static int createSlot() {
        long device = ALC10.alcGetContextsDevice(ALC10.alcGetCurrentContext());
        // Leave the first sends free for positional audio mods when the device offers several.
        send = ALC10.alcGetInteger(device, ALC_MAX_AUXILIARY_SENDS) - 1;
        if (send < 0) return -1;

        int effect = alGenEffects();
        int id = 0;
        try {
            if (effect == 0) return -1;
            alEffecti(effect, AL_EFFECT_TYPE, AL_EFFECT_REVERB);
            if (alGetEffecti(effect, AL_EFFECT_TYPE) != AL_EFFECT_REVERB) return -1;
            alEffectf(effect, AL_REVERB_DECAY_TIME, 0.85F);
            alEffectf(effect, AL_REVERB_GAINHF, 0.48F);
            alEffectf(effect, AL_REVERB_DECAY_HFRATIO, 0.65F);
            alEffectf(effect, AL_REVERB_REFLECTIONS_GAIN, 0.14F);
            id = alGenAuxiliaryEffectSlots();
            if (id == 0) return -1;
            alAuxiliaryEffectSloti(id, AL_EFFECTSLOT_EFFECT, effect);
            gain = 1.0F;
            if (AL10.alGetError() == AL10.AL_NO_ERROR) return id;
            alDeleteAuxiliaryEffectSlots(id);
            return -1;
        } finally {
            // The slot owns a copy of the configured effect.
            if (effect != 0) alDeleteEffects(effect);
            if (id == 0) AL10.alGetError();
        }
    }

    static boolean connect() {
        if (slot == 0) slot = createSlot();
        if (slot < 0) return false;
        users++;
        return true;
    }

    static void apply(int source, int filter, float wet) {
        if (gain != wet) {
            alAuxiliaryEffectSlotf(slot, AL_EFFECTSLOT_GAIN, wet);
            gain = wet;
        }
        // The reverb receives the same muffled signal as the direct path.
        AL11.alSource3i(source, AL_AUXILIARY_SEND_FILTER, slot, send, filter);
    }

    static void disconnect(int source) {
        AL11.alSource3i(source, AL_AUXILIARY_SEND_FILTER, AL_EFFECTSLOT_NULL, send, AL_FILTER_NULL);
        users--;
    }

    public static boolean allocated() {
        return slot > 0;
    }

    public static void releaseIfIdle() {
        if (users != 0) return;
        if (slot > 0) alDeleteAuxiliaryEffectSlots(slot);
        slot = 0;
    }
}
