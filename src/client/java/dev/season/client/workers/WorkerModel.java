package dev.season.client.workers;

import dev.season.Season;
import dev.season.workers.Face;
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
 * A person with the build of a player in a shalwar kameez. The long shirt goes on below the waist in two panels, one in front and one behind, open at the sides; they swing with the legs.
 * The left half of the picture is a normal player skin, the other parts are on the right. Keep the numbers the same as in tools/art/workers.cjs.
 */
final class WorkerModel extends HumanoidModel<WorkerState> {
	static final ModelLayerLocation LAYER = new ModelLayerLocation(Season.id("workers_worker"), "main");
	private final ModelPart front, back, bun, braid, mane, pouch, sack;

	WorkerModel(ModelPart root) {
		super(root);
		front = body.getChild("front");
		back = body.getChild("back");
		bun = head.getChild("bun");
		braid = head.getChild("braid");
		mane = head.getChild("mane");
		pouch = body.getChild("pouch");
		sack = body.getChild("sack");
	}

	static LayerDefinition create() {
		MeshDefinition mesh = PlayerModel.createMesh(CubeDeformation.NONE, false);
		PartDefinition head = mesh.getRoot().getChild("head"), body = mesh.getRoot().getChild("body");
		// The shirt is wide, and it ends at the waist here; the panels begin just inside of it.
		body.addOrReplaceChild("jacket", CubeListBuilder.create().texOffs(16, 32).addBox(-4, 0, -2, 8, 12, 4, new CubeDeformation(0.45f, 0.2f, 0.5f)), PartPose.ZERO);
		body.addOrReplaceChild("collar", CubeListBuilder.create().texOffs(104, 0).addBox(-3, 0.1f, -3, 6, 1, 6, new CubeDeformation(0.1f, 0.1f, 0)), PartPose.ZERO);
		body.addOrReplaceChild("front", CubeListBuilder.create().texOffs(64, 0).addBox(-4, 0, -2.05f, 8, 7, 2, new CubeDeformation(0.47f, 0, 0.47f)), PartPose.offset(0, 12, 0));
		body.addOrReplaceChild("back", CubeListBuilder.create().texOffs(84, 0).addBox(-4, 0, 0.05f, 8, 7, 2, new CubeDeformation(0.47f, 0, 0.47f)), PartPose.offset(0, 12, 0));
		body.addOrReplaceChild("pouch", CubeListBuilder.create().texOffs(104, 7).addBox(1, 10.4f, -4, 3, 3, 2), PartPose.ZERO);
		head.addOrReplaceChild("bun", CubeListBuilder.create().texOffs(64, 10).addBox(-2, -6, 4.3f, 4, 4, 3), PartPose.ZERO);
		head.addOrReplaceChild("braid", CubeListBuilder.create().texOffs(78, 10).addBox(-1, 0, -1, 2, 9, 2), PartPose.offset(3.7f, -2, -2.9f));
		head.addOrReplaceChild("mane", CubeListBuilder.create().texOffs(86, 10).addBox(-4, 0, 0, 8, 4, 1, new CubeDeformation(0.4f, 0, 0.1f)), PartPose.offset(0, -0.2f, 3.5f));
		PartDefinition sack = body.addOrReplaceChild("sack", CubeListBuilder.create().texOffs(64, 32).addBox(-4.5f, 0, 0, 9, 10, 6), PartPose.offsetAndRotation(0, -1, 2.5f, 0.12f, 0, 0));
		sack.addOrReplaceChild("knot", CubeListBuilder.create().texOffs(96, 32).addBox(-1.5f, -2, 1, 3, 2, 3), PartPose.ZERO);
		return LayerDefinition.create(mesh, 128, 64);
	}

	@Override public void setupAnim(WorkerState s) {
		super.setupAnim(s);
		Trade t = s.trade;
		boolean woman = s.face == Face.WOMAN;
		bun.visible = woman && (t == Trade.MINER || t == Trade.NAVVY);
		braid.visible = woman && (t == Trade.LUMBERJACK || t == Trade.SHEPHERD);
		mane.visible = woman && (t == Trade.GARDENER || t == Trade.MASON);
		pouch.visible = t == Trade.GARDENER || t == Trade.SHEPHERD;
		sack.visible = s.loaded;
		// Long hair hangs down, however the head is held.
		braid.xRot = -head.xRot * 0.8f;
		mane.xRot = Math.max(0, -head.xRot * 0.8f);
		// In a long shirt one takes shorter steps.
		if (s.act == Worker.Act.STAND) { rightLeg.xRot *= 0.75f; leftLeg.xRot *= 0.75f; }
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
		// The front of the shirt lies on the leg that is ahead, the back on the other one, so no leg comes through. Whoever sits, sits on the back of it.
		front.xRot = Math.min(-0.03f, Math.min(rightLeg.xRot, leftLeg.xRot)) - body.xRot;
		back.xRot = Math.max(0.03f, Math.max(rightLeg.xRot, leftLeg.xRot)) - body.xRot;
		back.visible = s.act != Worker.Act.SIT;
	}
}
