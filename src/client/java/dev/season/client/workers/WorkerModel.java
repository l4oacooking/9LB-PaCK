package dev.season.client.workers;

import dev.season.Season;
import dev.season.workers.Trade;
import dev.season.workers.Worker;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.util.Mth;

/**
 * A person with the build of a player, a nose, and things that belong to the trade: hats, a lamp, a beard, braids, a scarf, a pouch, and a sack on the back when they carry something.
 * The left half of the picture is a normal player skin, the other parts are on the right. Keep the numbers the same as in tools/art/workers.cjs.
 */
final class WorkerModel extends HumanoidModel<WorkerState> {
	static final ModelLayerLocation LAYER = new ModelLayerLocation(Season.id("workers_worker"), "main");
	private final ModelPart crown, brim, peak, lamp, beard, braids, scarf, pouch, sack;

	WorkerModel(ModelPart root) {
		super(root);
		crown = head.getChild("crown");
		brim = head.getChild("brim");
		peak = head.getChild("peak");
		lamp = head.getChild("lamp");
		beard = head.getChild("beard");
		braids = head.getChild("braids");
		scarf = body.getChild("scarf");
		pouch = body.getChild("pouch");
		sack = body.getChild("sack");
	}

	static LayerDefinition create() {
		MeshDefinition mesh = PlayerModel.createMesh(CubeDeformation.NONE, false);
		PartDefinition head = mesh.getRoot().getChild("head"), body = mesh.getRoot().getChild("body");
		head.addOrReplaceChild("nose", CubeListBuilder.create().texOffs(112, 0).addBox(-1, -4, -5, 2, 2, 1), PartPose.ZERO);
		head.addOrReplaceChild("crown", CubeListBuilder.create().texOffs(64, 13).addBox(-4, -9.7f, -4, 8, 3, 8, new CubeDeformation(0.8f)), PartPose.ZERO);
		head.addOrReplaceChild("brim", CubeListBuilder.create().texOffs(64, 0).addBox(-6, -6.9f, -6, 12, 1, 12), PartPose.ZERO);
		head.addOrReplaceChild("peak", CubeListBuilder.create().texOffs(96, 18).addBox(-4, 0, -4, 8, 1, 4), PartPose.offsetAndRotation(0, -6.9f, -4.4f, 0.16f, 0, 0));
		head.addOrReplaceChild("lamp", CubeListBuilder.create().texOffs(96, 13).addBox(-1.5f, -10.1f, -6.6f, 3, 3, 2), PartPose.ZERO);
		head.addOrReplaceChild("beard", CubeListBuilder.create().texOffs(64, 25).addBox(-4, -2, -4.7f, 8, 5, 1, new CubeDeformation(0.05f)), PartPose.ZERO);
		PartDefinition braids = head.addOrReplaceChild("braids", CubeListBuilder.create(), PartPose.ZERO);
		braids.addOrReplaceChild("right", CubeListBuilder.create().texOffs(110, 32).addBox(-5.4f, -2, -3.2f, 2, 6, 2), PartPose.rotation(0, 0, 0.06f));
		braids.addOrReplaceChild("left", CubeListBuilder.create().texOffs(110, 32).mirror().addBox(3.4f, -2, -3.2f, 2, 6, 2), PartPose.rotation(0, 0, -0.06f));
		body.addOrReplaceChild("scarf", CubeListBuilder.create().texOffs(64, 48).addBox(-4.5f, -0.6f, -2.6f, 9, 2, 5, new CubeDeformation(0.15f)), PartPose.ZERO);
		body.addOrReplaceChild("pouch", CubeListBuilder.create().texOffs(96, 38).addBox(-5, 9.2f, -3, 2, 4, 3, new CubeDeformation(0.1f)), PartPose.ZERO);
		PartDefinition sack = body.addOrReplaceChild("sack", CubeListBuilder.create().texOffs(64, 32).addBox(-4.5f, 0, 0, 9, 10, 6), PartPose.offsetAndRotation(0, -1, 2.3f, 0.12f, 0, 0));
		sack.addOrReplaceChild("knot", CubeListBuilder.create().texOffs(96, 32).addBox(-1.5f, -2, 1, 3, 2, 3), PartPose.ZERO);
		return LayerDefinition.create(mesh, 128, 64);
	}

	@Override public void setupAnim(WorkerState s) {
		super.setupAnim(s);
		Trade t = s.trade;
		crown.visible = true;
		brim.visible = t == Trade.GARDENER || t == Trade.SHEPHERD;
		peak.visible = t == Trade.MINER || t == Trade.NAVVY;
		lamp.visible = t == Trade.MINER;
		beard.visible = t == Trade.LUMBERJACK || t == Trade.SHEPHERD;
		braids.visible = t == Trade.GARDENER;
		scarf.visible = t == Trade.SHEPHERD || t == Trade.MASON;
		pouch.visible = t != Trade.SHEPHERD;
		sack.visible = s.loaded;
		// The braids and the beard hang down, however the head is held.
		braids.xRot = -head.xRot * 0.7f;
		if (s.act == Worker.Act.SIT) {
			root.y += 9.6f;
			// Hands on the knees, breathing.
			float breath = Mth.sin(s.ageInTicks * 0.08f);
			rightArm.xRot = -0.75f + breath * 0.03f;
			leftArm.xRot = -0.75f + breath * 0.03f;
			rightArm.zRot = -0.12f;
			leftArm.zRot = 0.12f;
			body.xRot = 0.05f;
		} else if (s.act == Worker.Act.CLIMB) {
			float pull = Mth.sin(s.ageInTicks * 0.55f);
			rightArm.xRot = -2.6f + pull * 0.45f;
			leftArm.xRot = -2.6f - pull * 0.45f;
			rightLeg.xRot = -0.5f - pull * 0.5f;
			leftLeg.xRot = -0.5f + pull * 0.5f;
		} else if (s.loaded) {
			// One hand holds the sack over the shoulder, and it is heavy.
			body.xRot = 0.14f;
			head.xRot += 0.05f;
			leftArm.xRot = -2.5f;
			leftArm.yRot = 0.5f;
			leftArm.zRot = -0.15f;
			leftArm.y += 0.5f;
		}
	}
}
