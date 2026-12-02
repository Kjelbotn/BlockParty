package no.bangerfabrikken.blockparty.client;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import no.bangerfabrikken.blockparty.podium.PodiumNpcEntity;

import java.util.Map;

/** Renders a real player model using the represented player's cached skin. */
public final class PodiumNpcRenderer extends LivingEntityRenderer<PodiumNpcEntity, PlayerModel<PodiumNpcEntity>> {
    public PodiumNpcRenderer(EntityRendererProvider.Context context) {
        super(context, new IdlePlayerModel(context), 0.35F);
    }

    @Override
    public ResourceLocation getTextureLocation(PodiumNpcEntity entity) {
        if (entity.getPlayerId() == null) return Player.DEFAULT_SKIN_LOCATION;
        GameProfile profile = new GameProfile(entity.getPlayerId(), entity.getPlayerName());
        Map<MinecraftProfileTexture.Type, ResourceLocation> textures =
                Minecraft.getInstance().getSkinManager().getInsecureSkin(profile);
        return textures.getOrDefault(MinecraftProfileTexture.Type.SKIN, Player.DEFAULT_SKIN_LOCATION);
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
