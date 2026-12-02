package no.bangerfabrikken.blockparty.client;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import no.bangerfabrikken.blockparty.podium.PodiumNpcEntity;

/** Renders a real player model using the represented player's resolved Minecraft skin. */
public final class PodiumNpcRenderer extends LivingEntityRenderer<PodiumNpcEntity, PlayerModel<PodiumNpcEntity>> {
    public PodiumNpcRenderer(EntityRendererProvider.Context context) {
        super(context, new IdlePlayerModel(context), 0.35F);
    }

    /** This renderer must never draw the entity type's fallback name above podium NPCs. */
    @Override
    protected boolean shouldShowName(PodiumNpcEntity entity) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(PodiumNpcEntity entity) {
        if (entity.getPlayerId() == null) return DefaultPlayerSkin.getDefaultTexture();
        GameProfile profile = entity.getSkinProfile();
        if (profile == null) return DefaultPlayerSkin.getDefaultTexture();
        return Minecraft.getInstance().getSkinManager().getOrLoad(profile)
                .getNow(DefaultPlayerSkin.get(entity.getPlayerId())).texture();
    }

    private static final class IdlePlayerModel extends PlayerModel<PodiumNpcEntity> {
        private IdlePlayerModel(EntityRendererProvider.Context context) {
            super(context.bakeLayer(ModelLayers.PLAYER), false);
        }

        @Override
        public void setupAnim(PodiumNpcEntity entity, float limbSwing, float limbSwingAmount,
                              float ageInTicks, float netHeadYaw, float headPitch) {
            super.setupAnim(entity, limbSwing, 0.0F, ageInTicks, netHeadYaw, headPitch);
            float idle = (float) Math.sin(ageInTicks * 0.045F);
            body.yRot = idle * 0.025F;
            rightArm.zRot = 0.025F + idle * 0.018F;
            leftArm.zRot = -0.025F - idle * 0.018F;
        }
    }
}
