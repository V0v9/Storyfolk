package dev.citest;

import com.mojang.logging.LogUtils;
import dev.frontline.Frontline;
import dev.frontline.GunItem;
import dev.storyfolk.client.screen.JournalScreen;
import dev.storyfolk.core.Dialogue;
import dev.storyfolk.client.screen.NpcEditorScreen;
import dev.storyfolk.core.NpcProfile;
import dev.storyfolk.menu.NpcInventoryMenu;
import dev.storyfolk.core.Views;
import dev.storyfolk.entity.NpcEntity;
import dev.storyfolk.network.Network;
import dev.storyfolk.server.ContentManager;
import dev.storyfolk.server.StoryService;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Сценарій: створити світ, перевірити функції, зняти скриншоти, вийти. */
@Mod.EventBusSubscriber(modid = "citest", value = Dist.CLIENT)
public final class CiClient {
    private static final Logger LOG = LogUtils.getLogger();

    private record Step(int delay, Runnable action) {
    }

    private static final List<Step> STEPS = new ArrayList<>();
    private static int index;
    private static int waited;
    private static int idle;
    private static int ready;
    private static int total;
    private static boolean created;
    private static boolean scripted;

    private CiClient() {
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        total++;
        if (!created) {
            if (mc.getOverlay() == null && mc.screen != null && ++idle > 40) {
                created = true;
                LOG.info("CITEST creating world");
                createWorld(mc);
            }
            return;
        }
        if (!scripted) {
            if (mc.level != null && mc.player != null && mc.screen == null && mc.getOverlay() == null
                    && ++ready > 100) {
                scripted = true;
                LOG.info("CITEST world ready");
                script();
            } else if (total > 4000) {
                LOG.error("CITEST FAIL world did not load, screen={}", mc.screen);
                shot("stuck");
                mc.stop();
            }
            return;
        }
        if (index >= STEPS.size()) {
            LOG.info("CITEST finished");
            mc.stop();
            return;
        }
        Step step = STEPS.get(index);
        if (waited++ < step.delay()) return;
        waited = 0;
        index++;
        try {
            step.action().run();
        } catch (Throwable t) {
            LOG.error("CITEST FAIL step {}", index, t);
        }
    }

    private static void createWorld(Minecraft mc) {
        LevelSettings settings = new LevelSettings("citest", GameType.CREATIVE, false, Difficulty.NORMAL,
                true, new GameRules(), WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel("citest", settings, new WorldOptions(1L, false, false),
                access -> access.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions());
    }

    // ---------- допоміжне ----------

    private static void at(int delay, Runnable action) {
        STEPS.add(new Step(delay, action));
    }

    private static void server(Consumer<ServerPlayer> action) {
        MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(() -> {
            try {
                action.accept(server.getPlayerList().getPlayers().get(0));
            } catch (Throwable t) {
                LOG.error("CITEST FAIL server action", t);
            }
        });
    }

    private static void run(ServerPlayer player, String command) {
        player.server.getCommands().performPrefixedCommand(
                player.createCommandSourceStack().withPermission(4), command);
    }

    private static void cmd(String command) {
        server(player -> run(player, command));
    }

    private static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        mc.gui.getChat().clearMessages(false);
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }

    private static void check(String name, boolean ok, Object info) {
        LOG.info("CITEST {} {} [{}]", ok ? "PASS" : "FAIL", name, info);
    }

    private static List<NpcEntity> npcs(ServerPlayer player, String name) {
        return player.serverLevel().getEntitiesOfClass(NpcEntity.class,
                new AABB(player.blockPosition()).inflate(64.0D), npc -> npc.profile().name.equals(name));
    }

    private static NpcEntity npc(ServerPlayer player, String name) {
        List<NpcEntity> found = npcs(player, name);
        if (found.isEmpty()) throw new IllegalStateException("no npc " + name);
        return found.get(0);
    }

    private static float zombieHealth(ServerPlayer player, String tag) {
        List<Zombie> found = player.serverLevel().getEntitiesOfClass(Zombie.class,
                new AABB(player.blockPosition()).inflate(64.0D), z -> z.getTags().contains(tag));
        return found.isEmpty() ? 0.0F : found.get(0).getHealth();
    }

    private static void zombie(String tag, double x, double z) {
        cmd("summon minecraft:zombie " + x + " -60 " + z + " {NoAI:1b,PersistenceRequired:1b,Tags:[\"" + tag
                + "\"],HandItems:[{},{}],ArmorItems:[{},{},{},{id:\"minecraft:leather_helmet\",Count:1b}]}");
    }

    private static void clearMobs() {
        cmd("kill @e[type=!minecraft:player]");
    }

    private static void hold(String item) {
        cmd("item replace entity @p weapon.mainhand with " + item);
    }

    private static ItemStack stack(String id) {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id)));
    }

    private static void spawnNpc(ServerPlayer player, int x, int z, String name, Consumer<NpcProfile> setup,
                                 String weapon) {
        NpcProfile profile = new NpcProfile();
        profile.name = name;
        profile.behavior = "STAY";
        setup.accept(profile);
        NpcEntity npc = NpcEntity.spawn(player.serverLevel(), new BlockPos(x, -60, z), 180.0F, profile);
        if (weapon != null) npc.setItemSlot(EquipmentSlot.MAINHAND, stack(weapon));
    }

    // ---------- сценарій ----------

    private static void script() {
        Minecraft mc = Minecraft.getInstance();
        at(5, () -> {
            cmd("gamerule sendCommandFeedback false");
            cmd("gamerule doDaylightCycle false");
            cmd("gamerule doMobSpawning false");
            cmd("gamerule doMobLoot false");
            cmd("time set noon");
            cmd("weather clear");
            clearMobs();
            cmd("tp @p 0.5 -60 0.5 0 0");
            cmd("setblock 0 -59 12 minecraft:red_wool");
        });
        at(20, () -> {
            List<String> errors = ContentManager.reload();
            check("content_loads", errors.isEmpty() && ContentManager.dialogues().containsKey("elder"), errors);
        });

        guns(mc);
        combat(mc);
        npcViews(mc);
        screens(mc);
        behaviours(mc);
    }

    private static void guns(Minecraft mc) {
        for (String gun : new String[] {"m4a1", "ak47", "mp5", "m1911", "m870", "awm"}) {
            at(5, () -> hold("frontline:" + gun + "{Ammo:5}"));
            at(30, () -> shot("gun_" + gun + "_hip"));
            at(2, () -> mc.options.keyUse.setDown(true));
            at(25, () -> shot("gun_" + gun + "_aim"));
            at(2, () -> mc.options.keyUse.setDown(false));
            at(10, () -> {
            });
        }
        // біг і приціл зі зброєю, перезарядка посередині
        at(2, () -> {
            hold("frontline:ak47{Ammo:0}");
            cmd("tp @p 0.5 -60 0.5 0 0");
        });
        at(20, () -> Frontline.CHANNEL.sendToServer(Frontline.Command.RELOAD));
        at(14, () -> shot("reload_ak47_early"));
        at(12, () -> shot("reload_ak47_mid"));
        at(7, () -> shot("reload_ak47_insert"));
        at(33, () -> {
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
        });
        at(14, () -> shot("sprint_ak47"));
        at(1, () -> {
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
            cmd("tp @p 0.5 -60 0.5 0 0");
        });
        // заряджання дробовика по набоях
        at(5, () -> hold("frontline:m870{Ammo:0}"));
        at(20, () -> Frontline.CHANNEL.sendToServer(Frontline.Command.RELOAD));
        at(24, () -> shot("reload_m870"));
        at(50, () -> {
        });
        // обвіси та режим вогню
        at(5, () -> {
            hold("frontline:m4a1{Ammo:30}");
            cmd("item replace entity @p weapon.offhand with frontline:suppressor");
        });
        at(10, () -> {
            Frontline.CHANNEL.sendToServer(Frontline.Command.ATTACH);
            Frontline.CHANNEL.sendToServer(Frontline.Command.MODE);
        });
        at(20, () -> {
            shot("suppressed_semi_m4");
            server(player -> {
                ItemStack held = player.getMainHandItem();
                check("attach_and_mode", GunItem.has(held, "Suppressor") && GunItem.has(held, "Semi")
                        && player.getOffhandItem().isEmpty(), held.getTag());
            });
        });
        at(2, () -> hold("frontline:m4a1{Ammo:30,Suppressor:1b}"));
        at(5, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        at(30, () -> shot("third_front_m4"));
        at(2, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        at(20, () -> shot("third_back_m4"));
        at(2, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        at(2, () -> {
            String[] items = {"m4a1", "ak47", "mp5", "m1911", "m870", "awm", "grenade", "suppressor", "grip"};
            for (int i = 0; i < items.length; i++) {
                cmd("item replace entity @p hotbar." + i + " with frontline:" + items[i]);
            }
        });
        at(30, () -> shot("hotbar_icons"));
        at(2, () -> cmd("clear @p"));
    }

    private static void combat(Minecraft mc) {
        // постріл гравця
        at(5, () -> {
            zombie("shot", 0.5, 8.5);
            hold("frontline:m4a1{Ammo:30}");
            cmd("tp @p 0.5 -60 0.5 0 3");
        });
        at(30, () -> mc.options.keyAttack.setDown(true));
        at(5, () -> shot("firing_m4"));
        at(10, () -> mc.options.keyAttack.setDown(false));
        at(10, () -> server(player -> {
            float health = zombieHealth(player, "shot");
            check("player_gun_damages", health < 20.0F, "zombie health " + health);
        }));
        // перезарядка
        at(5, () -> hold("frontline:m4a1{Ammo:0}"));
        at(20, () -> Frontline.CHANNEL.sendToServer(Frontline.Command.RELOAD));
        at(20, () -> shot("reloading_m4"));
        at(60, () -> server(player -> check("reload", GunItem.loaded(player.getMainHandItem()) == 30,
                GunItem.loaded(player.getMainHandItem()))));
        // граната
        at(5, () -> {
            clearMobs();
            zombie("boom", 0.5, 7.5);
            hold("frontline:grenade 4");
            cmd("tp @p 0.5 -60 0.5 0 12");
        });
        at(20, () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        at(100, () -> server(player -> {
            float health = zombieHealth(player, "boom");
            check("grenade_damages", health < 20.0F, "zombie health " + health);
        }));
    }

    private static void npcViews(Minecraft mc) {
        at(5, () -> {
            clearMobs();
            cmd("clear @p");
            cmd("tp @p 0.5 -60 0.5 0 5");
        });
        at(10, () -> server(player -> {
            spawnNpc(player, -3, 5, "Guard", p -> p.title = "Охорона", "frontline:m4a1");
            spawnNpc(player, -1, 5, "Archer", p -> p.title = "Лучник", "minecraft:bow");
            spawnNpc(player, 1, 5, "Elder", p -> {
                p.title = "Староста";
                p.dialogue = "elder";
                p.skin = "MHF_Villager";
                p.faction = "village";
            }, null);
            spawnNpc(player, 3, 5, "Giant", p -> {
                p.title = "Розмір 1.5";
                p.scale = 1.5;
                p.shop = "market";
                p.barks = "Свіжий хліб!";
            }, null);
            npc(player, "Giant").say("Свіжий хліб!");
        }));
        at(60, () -> shot("npcs_front"));
        at(2, () -> cmd("tp @p -6.5 -60 3.5 -70 8"));
        at(30, () -> shot("npcs_side"));

        // NPC стріляє зі зброї та з лука
        at(5, () -> {
            clearMobs();
            cmd("tp @p 8.5 -60 6.5 90 8");
        });
        at(10, () -> {
            server(player -> spawnNpc(player, 0, 3, "Gunner", p -> p.fightsMonsters = true, "frontline:m4a1"));
            zombie("gunned", 0.5, 12.5);
        });
        at(25, () -> shot("npc_shooting"));
        at(120, () -> server(player -> {
            float health = zombieHealth(player, "gunned");
            check("npc_gun_damages", health < 20.0F, "zombie health " + health);
        }));
        at(5, () -> {
            clearMobs();
        });
        at(10, () -> {
            server(player -> spawnNpc(player, 0, 3, "Bowman", p -> p.fightsMonsters = true, "minecraft:bow"));
            zombie("arrowed", 0.5, 12.5);
        });
        at(45, () -> shot("npc_bow"));
        at(150, () -> server(player -> {
            float health = zombieHealth(player, "arrowed");
            check("npc_bow_damages", health < 20.0F, "zombie health " + health);
        }));
    }

    private static void screens(Minecraft mc) {
        at(5, () -> {
            clearMobs();
            cmd("tp @p 0.5 -60 0.5 0 5");
        });
        at(10, () -> server(player -> {
            spawnNpc(player, 0, 3, "Elder", p -> {
                p.title = "Староста";
                p.dialogue = "elder";
            }, null);
            spawnNpc(player, 2, 3, "Trader", p -> p.shop = "market", null);
        }));
        at(20, () -> server(player -> StoryService.openEditor(player, npc(player, "Elder"))));
        at(30, () -> shot("screen_editor"));
        int[] tabs = {NpcEditorScreen.STATS, NpcEditorScreen.RESISTS, NpcEditorScreen.AI,
                NpcEditorScreen.ADVANCED, NpcEditorScreen.GLOBAL};
        for (int tab : tabs) {
            at(3, () -> ((NpcEditorScreen) mc.screen).showTab(tab));
            at(8, () -> shot("screen_editor_tab" + tab));
        }
        // інвентар: екран, копія предмета в слот, шанс випадіння
        at(5, () -> server(player -> {
            player.getInventory().setItem(9, new ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
            NpcInventoryMenu.open(player, npc(player, "Elder"));
        }));
        at(20, () -> {
            var menu = mc.player.containerMenu;
            mc.gameMode.handleInventoryMouseClick(menu.containerId, NpcInventoryMenu.GHOSTS, 0,
                    net.minecraft.world.inventory.ClickType.PICKUP, mc.player);
            mc.gameMode.handleInventoryMouseClick(menu.containerId, NpcInventoryMenu.EQUIPMENT, 0,
                    net.minecraft.world.inventory.ClickType.PICKUP, mc.player);
            mc.gameMode.handleInventoryMouseClick(menu.containerId, NpcInventoryMenu.GHOSTS, 0,
                    net.minecraft.world.inventory.ClickType.PICKUP, mc.player);
            mc.gameMode.handleInventoryMouseClick(menu.containerId, 0, 0,
                    net.minecraft.world.inventory.ClickType.PICKUP, mc.player);
            mc.gameMode.handleInventoryButtonClick(menu.containerId, 0);
        });
        at(15, () -> {
            shot("screen_inventory");
            server(player -> {
                var elder = npc(player, "Elder");
                check("inventory_drop", elder.drop(0).getCount() == 3 && elder.dropChance(0) == 75,
                        elder.drop(0) + " " + elder.dropChance(0));
            });
        });
        at(5, () -> {
            mc.player.closeContainer();
            cmd("clear @p");
        });
        at(10, () -> server(player -> {
            spawnNpc(player, -3, 3, "Looter", p -> {
                p.invulnerable = false;
                p.fireImmune = true;
                p.meleeResist = 100;
                p.drops.add("{id:\"minecraft:diamond\",Count:2b}");
                p.equipment.addAll(java.util.List.of("{id:\"minecraft:iron_sword\",Count:1b}"));
                p.animation = "SIT";
            }, null);
        }));
        at(20, () -> {
            cmd("tp @p -2.5 -60 0.5 0 10");
            server(player -> {
                var looter = npc(player, "Looter");
                boolean hurt = looter.hurt(looter.damageSources().onFire(), 5.0F)
                        || looter.hurt(looter.damageSources().playerAttack(player), 5.0F);
                check("resists", !hurt && looter.getMainHandItem().is(net.minecraft.world.item.Items.IRON_SWORD),
                        looter.getHealth() + " " + looter.getMainHandItem());
            });
        });
        at(10, () -> shot("npc_sitting"));
        at(5, () -> cmd("gamerule doMobLoot true"));
        at(5, () -> server(player -> npc(player, "Looter").kill()));
        at(10, () -> server(player -> {
            int found = player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    player.getBoundingBox().inflate(12.0D),
                    e -> e.getItem().is(net.minecraft.world.item.Items.DIAMOND)).size();
            check("drops_on_death", found > 0, found);
        }));
        at(5, () -> {
            cmd("gamerule doMobLoot false");
            cmd("kill @e[type=minecraft:item]");
        });
        at(5, () -> {
            mc.setScreen(null);
            Views.DialogueFile file = new Views.DialogueFile();
            file.id = "elder";
            Network.toServer("dlg_open", file);
        });
        at(30, () -> shot("screen_dialogue_editor"));
        at(5, () -> {
            mc.setScreen(null);
            server(player -> StoryService.interact(player, npc(player, "Elder")));
        });
        at(30, () -> shot("screen_dialogue"));
        at(5, () -> {
            Views.Pick pick = new Views.Pick();
            pick.index = 0;
            Network.toServer("choose", pick);
        });
        at(30, () -> {
            shot("screen_dialogue_after");
            server(player -> check("quest_starts", StoryService.state(player).quests.containsKey("zombie_hunt"),
                    StoryService.state(player).quests.keySet()));
        });
        at(5, () -> {
            if (mc.screen != null) mc.screen.onClose();
        });
        at(5, () -> zombie("quest", 6.5, 6.5));
        at(10, () -> cmd("damage @e[type=minecraft:zombie,tag=quest,limit=1] 100 minecraft:player_attack by @p"));
        at(40, () -> {
            shot("hud_quest");
            server(player -> {
                var progress = StoryService.state(player).quests.get("zombie_hunt");
                check("quest_counts_kill", progress != null && progress.counts[0] == 1,
                        progress == null ? null : progress.counts[0]);
            });
        });
        at(5, () -> mc.setScreen(new JournalScreen()));
        at(10, () -> shot("screen_journal"));
        at(5, () -> {
            mc.setScreen(null);
            server(player -> StoryService.interact(player, npc(player, "Trader")));
        });
        at(30, () -> shot("screen_shop"));
        at(5, () -> cmd("give @p minecraft:emerald 5"));
        at(10, () -> {
            Views.Pick pick = new Views.Pick();
            pick.index = 0;
            Network.toServer("buy", pick);
        });
        at(20, () -> server(player -> {
            int bread = player.getInventory().countItem(net.minecraft.world.item.Items.BREAD);
            int money = player.getInventory().countItem(net.minecraft.world.item.Items.EMERALD);
            check("shop_buy", bread == 4 && money == 4, bread + " bread, " + money + " emeralds");
        }));
        at(5, () -> {
            if (mc.screen != null) mc.screen.onClose();
            cmd("clear @p");
        });
        // збереження діалогу з редактора та шаблони
        at(5, () -> {
            Views.DialogueFile file = new Views.DialogueFile();
            file.id = "citest";
            file.dialogue = new Dialogue();
            Dialogue.Node node = new Dialogue.Node();
            node.text = "test";
            file.dialogue.nodes.put("start", node);
            Network.toServer("dlg_save", file);
        });
        at(20, () -> server(player -> check("dialogue_save",
                ContentManager.dialogues().containsKey("citest") && ContentManager.reload().isEmpty()
                        && ContentManager.dialogues().containsKey("citest"), ContentManager.dialogues().keySet())));
        at(5, () -> {
            cmd("tp @p 0.5 -60 2.5 0 5");
            cmd("storyfolk template save citest_tpl");
        });
        at(10, () -> cmd("storyfolk template spawn citest_tpl"));
        at(10, () -> server(player -> check("template", ContentManager.templates().contains("citest_tpl")
                && npcs(player, "Elder").size() + npcs(player, "Trader").size() >= 3,
                ContentManager.templates())));
    }

    private static void behaviours(Minecraft mc) {
        // вигляд NPC зі зброєю зблизька, збоку
        at(5, () -> {
            clearMobs();
            cmd("tp @p 2.5 -60 4.5 90 8");
        });
        at(10, () -> server(player -> {
            spawnNpc(player, 0, 4, "Rifleman", p -> p.title = "M4A1", "frontline:m4a1");
            spawnNpc(player, -1, 6, "Pistoleer", p -> p.title = "M1911", "frontline:m1911");
            spawnNpc(player, -1, 2, "Sniper", p -> p.title = "AWM", "frontline:awm");
            npcs(player, "Rifleman").forEach(n -> n.setYRot(0.0F));
        }));
        at(40, () -> shot("npc_guns_side"));
        // патруль
        at(5, () -> {
            clearMobs();
            cmd("tp @p 0.5 -60 -6.5 0 10");
        });
        at(10, () -> server(player -> {
            spawnNpc(player, 0, 0, "Patrol", p -> {
                p.behavior = "PATROL";
                p.patrol.add(new int[] {8, -60, 0});
                p.patrol.add(new int[] {0, -60, 0});
            }, null);
        }));
        at(80, () -> server(player -> check("patrol", npc(player, "Patrol").getX() > 3.0D,
                npc(player, "Patrol").position())));
        // війна фракцій і охорона гравця
        at(5, () -> {
            clearMobs();
            cmd("tp @p 0.5 -60 0.5 0 5");
        });
        at(10, () -> server(player -> {
            var bandits = new dev.storyfolk.core.Faction();
            bandits.enemies.add("village");
            ContentManager.factions().put("bandits", bandits);
            spawnNpc(player, -3, 8, "Bandit", p -> {
                p.faction = "bandits";
                p.invulnerable = false;
                p.health = 40;
            }, null);
            spawnNpc(player, 3, 8, "Villager", p -> {
                p.faction = "village";
                p.invulnerable = false;
                p.health = 40;
            }, null);
        }));
        at(100, () -> server(player -> check("faction_war",
                npcs(player, "Villager").isEmpty() || npc(player, "Villager").getHealth() < 40.0F,
                npcs(player, "Villager").isEmpty() ? "dead" : npc(player, "Villager").getHealth())));
        at(5, () -> {
            clearMobs();
            cmd("gamemode survival @p");
        });
        at(10, () -> {
            server(player -> spawnNpc(player, 2, 0, "Bodyguard", p -> {
                p.behavior = "FOLLOW";
                p.followPlayer = player.getUUID().toString();
            }, "minecraft:iron_sword"));
            zombie("threat", 0.5, 4.5);
        });
        at(20, () -> cmd("damage @p 1 minecraft:mob_attack by @e[type=minecraft:zombie,tag=threat,limit=1]"));
        at(100, () -> server(player -> {
            float health = zombieHealth(player, "threat");
            check("bodyguard", health < 20.0F, "zombie health " + health);
        }));
        at(5, () -> {
            clearMobs();
            cmd("gamemode creative @p");
        });

        // відродження
        at(5, () -> {
            clearMobs();
            cmd("tp @p 0.5 -60 0.5 0 10");
        });
        at(10, () -> server(player -> spawnNpc(player, 3, 3, "Phoenix", p -> {
            p.invulnerable = false;
            p.respawnSeconds = 3;
        }, null)));
        at(10, () -> server(player -> npc(player, "Phoenix").kill()));
        at(140, () -> server(player -> check("respawn", npcs(player, "Phoenix").size() == 1,
                npcs(player, "Phoenix").size())));
        // слідування
        at(5, () -> server(player -> spawnNpc(player, 2, 2, "Friend", p -> {
            p.behavior = "FOLLOW";
            p.followPlayer = player.getUUID().toString();
        }, null)));
        at(10, () -> cmd("tp @p 14.5 -60 2.5 0 10"));
        at(160, () -> server(player -> {
            double distance = Math.sqrt(npc(player, "Friend").distanceToSqr(player));
            check("follow", distance < 6.0D, distance);
        }));
        // сон уночі
        at(5, () -> {
            clearMobs();
            cmd("tp @p 0.5 -60 0.5 0 25");
            cmd("setblock 2 -60 4 minecraft:red_bed[part=foot,facing=south]");
            cmd("setblock 2 -60 5 minecraft:red_bed[part=head,facing=south]");
        });
        at(10, () -> {
            server(player -> spawnNpc(player, 2, 5, "Sleeper", p -> p.behavior = "SCHEDULE", null));
            cmd("time set midnight");
        });
        at(120, () -> {
            shot("npc_sleeping");
            server(player -> {
                LivingEntity sleeper = npc(player, "Sleeper");
                check("sleeps_at_night", sleeper.isSleeping(), sleeper.position());
            });
        });
        at(10, () -> cmd("time set noon"));
        at(60, () -> server(player -> check("wakes_at_day", !npc(player, "Sleeper").isSleeping(), "")));
        at(20, () -> {
        });
    }
}
