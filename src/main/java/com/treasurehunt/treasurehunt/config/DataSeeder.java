package com.treasurehunt.treasurehunt.config;

import com.treasurehunt.treasurehunt.model.GameMap;
import com.treasurehunt.treasurehunt.model.Treasure;
import com.treasurehunt.treasurehunt.repository.GameMapRepository;
import com.treasurehunt.treasurehunt.repository.TreasureRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

@Component
public class DataSeeder implements CommandLineRunner {

    private final GameMapRepository maps;
    private final TreasureRepository treasures;

    public DataSeeder(GameMapRepository maps, TreasureRepository treasures) {
        this.maps = maps;
        this.treasures = treasures;
    }

    @Override
    public void run(String... args) {
        if (maps.count() > 0) return;   // already seeded

        seed(new GameMap("Pirate Cove", "Hidden bays and sunken chests.", "🏴‍☠️", "#2b8cbe", 12, 8),
             new String[][]{{"Gold Doubloon", "🪙", "10"}, {"Silver Goblet", "🏆", "20"},
                            {"Ruby Necklace", "📿", "30"}, {"Captain's Chest", "🧰", "50"},
                            {"Pearl", "🦪", "15"}, {"Old Compass", "🧭", "25"}});

        seed(new GameMap("Jungle Ruins", "Ancient temples deep in the vines.", "🌴", "#2e9e5b", 12, 8),
             new String[][]{{"Jade Idol", "🗿", "30"}, {"Golden Mask", "🎭", "50"},
                            {"Emerald", "💚", "25"}, {"Stone Tablet", "🪨", "15"},
                            {"Ancient Coin", "🪙", "10"}, {"Sun Amulet", "☀️", "40"}});

        seed(new GameMap("Frozen Peaks", "Treasure buried under the ice.", "🏔️", "#6aa6d8", 12, 8),
             new String[][]{{"Ice Crystal", "💎", "30"}, {"Frost Crown", "👑", "50"},
                            {"Yeti Fang", "🦷", "20"}, {"Snow Pearl", "⚪", "15"},
                            {"Polar Gem", "🔷", "25"}, {"Old Lantern", "🏮", "10"}});

        seed(new GameMap("Desert Dunes", "Lost caravans and buried gold.", "🏜️", "#d9923b", 12, 8),
             new String[][]{{"Gold Bar", "🥇", "40"}, {"Scarab Gem", "🪲", "30"},
                            {"Sand Pearl", "🦪", "15"}, {"Royal Ring", "💍", "50"},
                            {"Brass Lamp", "🪔", "20"}, {"Copper Coin", "🪙", "10"}});
    }

    private void seed(GameMap map, String[][] items) {
        GameMap saved = maps.save(map);

        // pick unique random cells for the treasures
        List<int[]> cells = new ArrayList<>();
        for (int x = 0; x < saved.getWidth(); x++)
            for (int y = 0; y < saved.getHeight(); y++)
                cells.add(new int[]{x, y});
        Collections.shuffle(cells, new Random());

        for (int i = 0; i < items.length; i++) {
            int[] c = cells.get(i);
            treasures.save(new Treasure(saved.getId(), items[i][0], items[i][1],
                    Integer.parseInt(items[i][2]), c[0], c[1]));
        }
    }
}