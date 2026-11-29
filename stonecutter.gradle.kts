plugins {
	id("dev.kikugie.stonecutter")
}

// The newest version in mod.yml. The setupMod task keeps it in step.
stonecutter active "26.3"

// Sources are written against the newest version. These replacements rename
// things back for older versions, so renames need no `//? if` blocks in code.
// replace(old, new) turns `old` into `new` when the condition holds, and back otherwise.
// https://stonecutter.kikugie.dev/wiki/v2/reference/syntax/replacements
stonecutter parameters {
	replacements {
		// 1.21.11: ResourceLocation was renamed to Identifier, RenderType moved.
		string(current.parsed >= "1.21.11") {
			replace("ResourceLocation", "Identifier")
			replace(".location()", ".identifier()")
			replace("net.minecraft.client.renderer.RenderType;", "net.minecraft.client.renderer.rendertype.RenderType;")
		}
		// 26.1 (unobfuscated): Fabric API took Mojang's names.
		string(current.parsed >= "26.1") {
			replace("ClientCommandManager", "ClientCommands")
			replace("keybinding.v1.KeyBindingHelper", "keymapping.v1.KeyMappingHelper")
			replace("KeyBindingHelper.registerKeyBinding(", "KeyMappingHelper.registerKeyMapping(")
			replace("source.getWorld()", "source.getLevel()")
			replace("rendering.v1.world.", "rendering.v1.level.")
			replace("WorldRenderEvents", "LevelRenderEvents")
			replace("WorldRenderContext", "LevelRenderContext")
			replace("accessWidener v2 named", "classTweaker v1 official")
			replace("PayloadTypeRegistry.playC2S()", "PayloadTypeRegistry.serverboundPlay()")
			replace("PayloadTypeRegistry.playS2C()", "PayloadTypeRegistry.clientboundPlay()")
		}
		// 26.2: the current screen moved from Minecraft to Gui.
		string(current.parsed >= "26.2") {
			replace("client.screen", "client.gui.screen()")
			replace("client.setScreen(", "client.gui.setScreen(")
		}
	}
}
