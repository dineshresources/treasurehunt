package com.treasurehunt.treasurehunt.config;

import com.treasurehunt.treasurehunt.model.GameMap;
import com.treasurehunt.treasurehunt.model.Treasure;
import com.treasurehunt.treasurehunt.repository.GameMapRepository;
import com.treasurehunt.treasurehunt.repository.MapPlayerRepository;
import com.treasurehunt.treasurehunt.repository.TreasureRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class DataSeeder implements CommandLineRunner {

    private final GameMapRepository maps;
    private final TreasureRepository treasures;
    private final MapPlayerRepository mapPlayers;

    public DataSeeder(GameMapRepository maps, TreasureRepository treasures, MapPlayerRepository mapPlayers) {
        this.maps = maps;
        this.treasures = treasures;
        this.mapPlayers = mapPlayers;
    }

    @Override
    public void run(String... args) {
        // maps with an underground level already exist? nothing to do
        if (maps.findAll().stream().anyMatch(m -> m.getLowerTiles() != null)) return;

        treasures.deleteAll();
        mapPlayers.deleteAll();
        maps.deleteAll();

        seed("Pirate Cove", "Sail between islands. Caves hide extra loot.", "🏴‍☠️", "#2b8cbe", "pirate", 1L,
             new String[][]{{"Gold Doubloon", "🪙", "10"}, {"Silver Goblet", "🏆", "20"},
                            {"Ruby Necklace", "📿", "30"}, {"Captain's Chest", "🧰", "50"},
                            {"Pearl", "🦪", "15"}, {"Old Compass", "🧭", "25"},
                            {"Rum Barrel", "🛢️", "20"}, {"Jeweled Dagger", "🗡️", "35"}},
             new String[][]{{"Smuggler's Hoard", "💰", "60"}, {"Black Pearl", "⚫", "45"}, {"Ghost Coin", "🪙", "30"}});

        seed("Jungle Ruins", "Beware the waterfalls at the end of the river.", "🌴", "#2e9e5b", "jungle", 2L,
             new String[][]{{"Jade Idol", "🗿", "30"}, {"Golden Mask", "🎭", "50"},
                            {"Emerald", "💚", "25"}, {"Stone Tablet", "🪨", "15"},
                            {"Ancient Coin", "🪙", "10"}, {"Sun Amulet", "☀️", "40"},
                            {"Orchid", "🌺", "20"}, {"Crystal Skull", "💀", "45"}},
             new String[][]{{"Temple Relic", "🏺", "60"}, {"Underground Gem", "💎", "50"}, {"Bat Idol", "🦇", "30"}});

        seed("Frozen Peaks", "Glowing portals link the ice fields. Ice caves below.", "🏔️", "#6aa6d8", "frozen", 3L,
             new String[][]{{"Ice Crystal", "💎", "30"}, {"Frost Crown", "👑", "50"},
                            {"Yeti Fang", "🦷", "20"}, {"Snow Pearl", "⚪", "15"},
                            {"Polar Gem", "🔷", "25"}, {"Old Lantern", "🏮", "10"},
                            {"Mammoth Tusk", "🦣", "35"}, {"Aurora Orb", "🔮", "40"}},
             new String[][]{{"Frozen Heart", "💙", "60"}, {"Glacier Gem", "🔹", "45"}, {"Cave Pearl", "⚪", "30"}});

        seed("Desert Dunes", "Cacti, dunes, an oasis and buried tombs.", "🏜️", "#d9923b", "desert", 4L,
             new String[][]{{"Gold Bar", "🥇", "40"}, {"Scarab Gem", "🪲", "30"},
                            {"Sand Pearl", "🦪", "15"}, {"Royal Ring", "💍", "50"},
                            {"Brass Lamp", "🪔", "20"}, {"Copper Coin", "🪙", "10"},
                            {"Pharaoh Mask", "🎭", "45"}, {"Ancient Scroll", "📜", "25"}},
             new String[][]{{"Tomb Treasure", "👑", "60"}, {"Sacred Cat", "🐈", "45"}, {"Canopic Jar", "🏺", "30"}});
    }

    private void seed(String name, String desc, String emoji, String color, String theme, long seed,
                      String[][] items, String[][] caveItems) {
        MapGenerator.Result gen = MapGenerator.generate(theme, items.length, seed);

        // waterfall cells (if any) drop players into the cave, so the cave must be open there
        List<int[]> falls = new ArrayList<>();
        String t = gen.tiles();
        for (int i = 0; i < t.length(); i++) {
            if (t.charAt(i) == 'F') falls.add(new int[]{i % MapGenerator.SIZE, i / MapGenerator.SIZE});
        }
        CaveGenerator.Result cave = CaveGenerator.generate(MapGenerator.CAVES, caveItems.length, falls, seed * 31 + 7);

        GameMap saved = maps.save(new GameMap(name, desc, emoji, color,
                MapGenerator.SIZE, MapGenerator.SIZE, theme, gen.tiles(), cave.tiles()));

        for (int i = 0; i < items.length && i < gen.treasureCells().size(); i++) {
            int[] c = gen.treasureCells().get(i);
            treasures.save(new Treasure(saved.getId(), items[i][0], items[i][1],
                    Integer.parseInt(items[i][2]), c[0], c[1], 0));
        }
        for (int i = 0; i < caveItems.length && i < cave.treasureCells().size(); i++) {
            int[] c = cave.treasureCells().get(i);
            treasures.save(new Treasure(saved.getId(), caveItems[i][0], caveItems[i][1],
                    Integer.parseInt(caveItems[i][2]), c[0], c[1], 1));
        }
    }
}