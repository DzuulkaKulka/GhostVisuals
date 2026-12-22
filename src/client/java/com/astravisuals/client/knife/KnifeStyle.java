package com.astravisuals.client.knife;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** The looks of the knife. All of them share the model and its texture layout, so a new one needs only a texture and a line here. */
public enum KnifeStyle {
	DEFAULT, FADE, RUBY, SAPPHIRE, EMERALD, BLACK_PEARL, WHITE, PURPLE, PINK, BLACK, GOLD;

	private static final KnifeStyle[] ALL = values();

	/** Also the name of the texture and what to write to a settings file. */
	public final String id = name().toLowerCase(Locale.ROOT);
	final Identifier texture = Knife.id(ordinal() == 0 ? "textures/item/butterfly.png" : "textures/style/" + id + ".png");

	public KnifeStyle next() {
		return ALL[(ordinal() + 1) % ALL.length];
	}

	public Component title() {
		return Component.translatable("style.butterfly." + id);
	}

	/** DEFAULT for a name that does not exist. */
	public static KnifeStyle byId(String id) {
		for (KnifeStyle style : ALL) {
			if (style.id.equals(id)) {
				return style;
			}
		}
		return DEFAULT;
	}
}
