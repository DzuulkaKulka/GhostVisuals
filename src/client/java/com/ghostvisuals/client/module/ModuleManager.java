package com.ghostvisuals.client.module;

import com.ghostvisuals.client.module.modules.visuals.Hud;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class ModuleManager {
    private static ModuleManager instance;
    private final List<Module> modules = new ArrayList<>();

    public static ModuleManager getInstance() {
        if (instance == null) {
            instance = new ModuleManager();
        }
        return instance;
    }

    private ModuleManager() {
        register(new Hud());
        register(new SmartChat());
        register(new GameFont());
        register(new AlwaysSprint());
        register(new com.ghostvisuals.client.module.modules.player.OldWalking());
        register(new Fullbright());
        register(new Freelook());
        register(new CameraDistance());
        register(new Zoom());
        register(new Crosshair());
        register(new Tracers());
        register(new com.ghostvisuals.client.module.modules.visuals.Lyrics3D());
        register(new com.ghostvisuals.client.module.modules.visuals.Sky());
        register(new com.ghostvisuals.client.module.modules.visuals.ViewModel());
        register(new com.ghostvisuals.client.module.modules.visuals.Swing());
        register(new com.ghostvisuals.client.module.modules.visuals.KnifeModule());
        register(new com.ghostvisuals.client.module.modules.visuals.Particles());
        register(new com.ghostvisuals.client.module.modules.visuals.SkinChanger());
        register(new com.ghostvisuals.client.module.modules.player.FakePlayer());
        register(new com.ghostvisuals.client.module.modules.visuals.KillEffects());
        register(new com.ghostvisuals.client.module.modules.visuals.TargetEffects());
        register(new com.ghostvisuals.client.module.modules.visuals.HandChams());
        register(new com.ghostvisuals.client.module.modules.visuals.PlayerChams());
        register(new com.ghostvisuals.client.module.modules.visuals.ChinaHat());
        register(new com.ghostvisuals.client.module.modules.visuals.Trails());
        register(new com.ghostvisuals.client.module.modules.visuals.JumpCircles());
        register(new com.ghostvisuals.client.module.modules.visuals.DamageNumbers());
        register(new com.ghostvisuals.client.module.modules.visuals.HitboxColor());
        register(new com.ghostvisuals.client.module.modules.visuals.TotemCustomizer());
        register(new com.ghostvisuals.client.module.modules.visuals.ColorSaturation());
        register(new com.ghostvisuals.client.module.modules.visuals.MotionBlur());
        register(new com.ghostvisuals.client.module.modules.visuals.AspectRatio());
        register(new com.ghostvisuals.client.module.modules.player.HitSounds());
        register(new com.ghostvisuals.client.module.modules.player.NameChanger());
    }

    private void register(Module module) {
        modules.add(module);
    }

    public List<Module> getModules() {
        return modules;
    }

    public List<Module> getByCategory(Category category) {
        return modules.stream().filter(m -> m.getCategory() == category)
                .collect(Collectors.toList());
    }

    public void onTick() {
        SmartChat.refresh();
        GameFont.refresh();
        for (Module module : modules) {
            if (module.isEnabled()) {
                module.onTick();
            }
        }
    }
}