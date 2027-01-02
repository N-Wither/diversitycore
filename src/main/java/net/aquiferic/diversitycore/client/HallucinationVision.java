package net.aquiferic.diversitycore.client;

/** Client-only state shared by the camera, post-processing and sound engine. */
public interface HallucinationVision {
    float diversitycore$hallucinationStrength(float partialTick);

    HallucinationFilter.Mix diversitycore$audioMix();

    /** RGB offset multiplier before the shared fade is applied. */
    float diversitycore$channelOffset(float partialTick);
}
