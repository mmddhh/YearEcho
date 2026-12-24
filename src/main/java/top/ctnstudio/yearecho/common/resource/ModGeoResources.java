package top.ctnstudio.yearecho.common.resource;

import net.minecraft.resources.ResourceLocation;
import top.ctnstudio.yearecho.YearEcho;

public class ModGeoResources {
	private static final String MODEL_FOLDER = "geo/entity/";
	private static final String TEXTURE_FOLDER = "entity/";

	public static ResourceLocation model(String name) {
		return model(YearEcho.id(name));
	}

	public static ResourceLocation model(ResourceLocation name) {
		return name.withPath(MODEL_FOLDER + path(name.getPath().equals("firecracker_match") ? "firecracker_normal" : name.getPath()) + ".geo.json");
	}

	public static ResourceLocation texture(String name) {
		return texture(YearEcho.id(name));
	}

	public static ResourceLocation texture(ResourceLocation name) {
		return textureSprite(name).withPath(path -> "textures/" + path + ".png");
	}

	public static ResourceLocation textureSprite(ResourceLocation name) {
		return name.withPath(TEXTURE_FOLDER + path(name.getPath()));
	}

	public static String path(String id) {
		return switch (id) {
			case "caishen", "festival_child", "nian_beast" -> "mob/" + id;
			case "iron_basin", "iron_bucket", "lighter", "broom", "writing_brush", "grain_shovel" -> "tool/" + id;
			case "caishen_print", "caishen_statue", "couplet_banner", "diamond_painting", "fu", "guzheng",
					"guzheng_stand", "sanzhuxiang", "sanzhuxiang_lit", "kitchen_god_altar", "paper_cut", "qin_qiong_print", "red_lantern",
					"vertical_couplet", "yuchi_gong_print", "zhong_kui_print", "incense_burner", "festival_lantern" -> "decoration/" + id;
			case "rocket_chair", "oak_rocket_chair", "bamboo_rocket_chair",
					"firework_rack", "firework_workbench", "iron_flower", "sky_monkey" -> "firework/" + id;
			case "fast_fuse", "fuse", "green_fuse", "red_fuse", "strong_fuse", "white_fuse", "yellow_fuse" -> "firework/fuse/" + id;
			case "baoding_braised_chicken", "beijing_sauce_pork", "braised_lions_head",
					"candied_sweet_potato", "candy", "crispy_pork", "dumpling", "ginger_cola",
					"grandmas_pickled_greens", "jianfu_pork", "kitchen_god_candy", "laba_garlic", "laba_porridge",
					"langfang_pork_garlic_scapes", "pine_nut_corn", "poon_choi", "porcelain_plate", "red_date",
					"rice_cake", "roast_chicken", "tangyuan", "whole_fish", "yuanxiao" -> "food/" + id;
			case "copper_coin", "dragon_dance", "festival_guide", "gold_ingot_sycee", "lantern_riddle",
					"lion_dance", "lion_dance_token", "lucky_money", "red_envelope", "red_envelope_open",
					"red_envelope_sealed", "red_paper", "sheet_music" -> "tradition/" + id;
			case "firecracker_normal" -> "firecracker/normal";
			case "firecracker_large" -> "firecracker/large";
			case "firecracker_match" -> "firecracker/match";
			case "firecracker_snap" -> "firecracker/snap";
			case "firecracker_chain" -> "firecracker/chain";
			case "firecracker_two_stage" -> "firecracker/two_stage";
			case "big_red_firecracker" -> "firecracker/big_red";
			case "firework_tube_normal" -> "firework/tube/normal";
			case "firework_tube_large" -> "firework/tube/large";
			case "firework_tube_long" -> "firework/tube/long";
			case "firework_sparkler" -> "firework/sparkler";
			case "firework_rocket" -> "firework/rocket";
			case "firework_sparkler_lit" -> "firework/sparkler_lit";
			default -> id;
		};
	}
}
