plugins {
	id("dev.kikugie.stonecutter")
}

// The newest version in settings.gradle.kts.
stonecutter active "26.3"

// Renames between versions, so that code needs no `//? if` blocks for them:
// https://stonecutter.kikugie.dev/wiki/v2/reference/syntax/replacements
stonecutter parameters {
	replacements {
		string(current.parsed >= "1.21.11") {
			replace("ResourceLocation", "Identifier")
			replace(".location()", ".identifier()")
			replace("net.minecraft.client.renderer.RenderType;", "net.minecraft.client.renderer.rendertype.RenderType;")
		}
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
		string(current.parsed >= "26.2") {
			replace("client.screen", "client.gui.screen()")
			replace("client.setScreen(", "client.gui.setScreen(")
		}
	}
}
