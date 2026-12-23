# DECISIONS.md

**Name:** Rajvardhan Dutt Sharma

**Added Extra Feature:** An Environmental Power-Up System with three abilities: Eco Shield, Speed Boost and Regeneration.

I added three tests for these abilities. They check that Eco Shield blocks an incoming attack, Speed Boost temporarily increases movement speed and then returns it to normal, and Regeneration restores health without exceeding the maximum health limit. The three power-ups give the player different ways to deal with enemies and manage their health during the later levels. The three tests check that each ability works correctly, including the shield blocking one attack, the speed boost ending after its duration, and regeneration restoring health without exceeding the maximum.

## Decomposition

| Step | What will be built | Oracle |
| ---- | ------------------------------------------------------------------------------------------ | -------------- |
| 1 | Set up the starter environment, game rendering and player character | Eyes + compile |
| 2 | Build the initial city map with buildings, roads, sidewalks and other objects | Eyes + compile |
| 3 | Add more buildings and street details to make the city less repetitive | Eyes + run |
| 4 | Add parks, trees, bushes, ponds, dirt and walking paths | Eyes + run |
| 5 | Expand the world to 1600×1200 and add camera scrolling while keeping the window at 800×600 | Eyes + compile |
| 6 | Make the player appear behind trees and streetlights when walking behind them | Eyes + run |
| 7 | Turn selected city blocks into an abandoned industrial district | Eyes + run |
| 8 | Add rubbish, damaged areas and pollution details around the industrial district | Eyes + run |
| 9 | Add the pollution effect around the abandoned factory. | Eyes + run |
| 10 | Add plastic bottle collection and carrying | Test + run |
| 11 | Add recycling dumpsters, their deposit limits and the total deposited bottle counter | Test + run |
| 12 | Add player health, damage handling and the hearts HUD | Test + run |
| 13 | Add collision detection with boundaries matching the visible footprints of buildings, trees, dumpsters and other solid objects | Test + run |
| 14 | Add Acid Slimes and their patrol movement, attacks and slime-ball projectiles | Test + run |
| 15 | Make the player automatically attack nearby enemies and add an attack cooldown | Test + run |
| 16 | Add the arrow-shaped reload indicator to the HUD | Eyes + run |
| 17 | Add Pollution Ghosts that chase the player | Test + run |
| 18 | Add three levels with increasing difficulty | Test + run |
| 19 | Add level objectives and the next-level skip feature | Eyes + run |
| 20 | Add Game Over and You Won screens with restart options | Eyes + run |
| 21 | Create the pixel-art title screen and transition into the game | Eyes + run |
| 22 | TWIST: Create the collectible Eco Shield power-up and implement its ability to block one incoming enemy attack | Test + run |
| 23 | TWIST: Create the collectible Speed Boost power-up and implement its temporary movement speed increase | Test + run |
| 24 | TWIST: Create the collectible Regeneration power-up and implement its ability to restore player health without exceeding the maximum health limit | Test + run |

## A Tour for the Grader

| Requirement | Where to see it |
| ---------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Two kinds of opponents | Acid Slimes appear in Level 2. They patrol and throw slime-ball projectiles. Pollution Ghosts appear in Level 3 and chase the player. Both types are present together in Level 3. |
| Three kinds of things in the world | Buildings, trees and dustbins act as obstacles. The player collides with them and cannot walk through them. Plastic bottles can also be picked up and deposited in the recycling dumpsters. |
| Three stages | Level 1 focuses on collecting and recycling bottles. Acid Slimes are added in Level 2. Level 3 includes both Acid Slimes and Pollution Ghosts. |
| Animation | The player, Acid Slimes and Pollution Ghosts have animated sprites. Trees and recycling dumpsters also have animations. |
| Controls | Use WASD to move. Press E to interact with recycling dumpsters. Press N to skip to the next level. The player automatically attacks enemies when they enter attack range. |
| Game Over, You Won and Restart | The Game Over screen appears when the player's health reaches zero, while the You Won screen appears after completing the game objective. Both screens provide an option to restart the game. |
| Twist | Eco Shield blocks an enemy attack, Speed Boost temporarily increases movement speed, and Regeneration restores the player's health. |

## Decision Log

### Entry 1: Expanding the City World

**Decomposition Step: 5**

**Prompt(s):** Expand the world from 800×600 to 1600×1200, but keep the game window at 800×600. The player should be able to explore the larger map, and the existing visual style should stay the same. The visible window of the game should follow the player sprite.

**Result:** ACCEPTED. The world was expanded, and a camera was added to follow the player.

**Verified by:** I compiled the Java files and got a `javac` exit code of 0. I also checked different parts of the map to make sure the objects appeared in the right places. I also moved the sprite to verify the camera movement.

**Went wrong:** Some objects still had positions based on the original 800×600 map. I had to adjust their coordinates after expanding the world.

### Entry 2: Changing the City Layout

**Decomposition Step: 3**

**Prompt(s):** Make the city more detailed and less repetitive. Add more buildings and street details. I also wanted the layout to look less symmetrical and more like an actual city.

**Result:** ACCEPTED after a few changes. More buildings and street details were added.

**Verified by:** I checked screenshots of the map and looked at the building placement and road layout.

**Went wrong:** The walking path overlapped the pond, some roads did not connect properly, some cars faced the wrong direction, and the building on the right was incomplete. I pointed these out so they could be fixed.

### Entry 3: Creating the Abandoned Industrial District

**Decomposition Step: 7**

**Prompt(s):** Turn the original pond block and the block immediately to its right into one abandoned industrial area. Remove the existing objects in those blocks and use the industrial building sprites I uploaded. Keep the buildings within the original area and leave the surrounding roads and sidewalks unchanged.

**Result:** ACCEPTED after a few revisions. The two blocks were turned into an industrial area with abandoned buildings and more rubbish.

**Verified by:** I checked screenshots of the updated map to see where the buildings and rubbish had been placed.

**Went wrong:** Some of the old objects, including light poles, were still there after the first attempt. I clarified that everything inside both blocks had to be removed before adding the new buildings.

### Entry 4: Making the Player Walk Behind Objects

**Decomposition Step: 6**

**Prompt(s):** Make the player appear behind trees and streetlights when walking behind them. The player should also appear in front of them when walking in front. The drawing order should change based on the player's position.

**Result:** ACCEPTED. The drawing order was adjusted based on the player's position, allowing trees and streetlights to appear in front of the player when walking behind them and behind the player when walking in front of them.

**Verified by:** I moved the player around trees and streetlights and checked that the character appeared on the correct side of each object.

**Went wrong:** No major issues came up during this change. It worked as intended.

### Entry 5: Changing the Pollution Effect

**Decomposition Step: 9**

**Prompt(s):** Add a pollution effect around the abandoned factory. The factory should be at the centre, with the surrounding area getting darker. The effect should gradually fade as it spreads out and blend into the grass instead of darkening the whole map.

**Result:** The first version was REJECTED because it displayed the pollution as separate dark circular rings around the factory. The rings were clearly visible as individual shapes, so the effect looked more like several black circles placed on the ground than pollution spreading from the factory. I asked for the effect to be revised. The second version used a softer gradient, with the darkness strongest near the factory and fading out into the surrounding grass. I ACCEPTED this version because the transition was smoother and the pollution looked more connected to the environment.

**Diff:** The first version used separate dark circular rings. The revised version used a softer gradient that faded into the surrounding grass.

**Reason for rejection:** I didn't like the first version because the black rings looked too artificial. I wanted the pollution to spread more naturally from the factory, without visible separate circles.

**Verified by:** I compared screenshots of the two versions. In the first screenshot, the dark rings stood out as separate circles. In the revised screenshot, the darker area blended gradually into the grass and was strongest closer to the factory. This matched the effect I had asked for.

### Entry 6: Fixing Acid Slime Movement and Attacks

**Decomposition Step: 14**

**Prompt(s):** Make the Acid Slimes smaller and slower. Reduce their size to 60% of the original and their movement speed to 50%. Also, make them attack the player as soon as the player enters their attack range, even if they have not reached their designated patrol location. Adjust their attack range and projectile behaviour as well.

**Result:** ACCEPTED after adjustments. The Acid Slimes now move at half their original speed and are 60% of their original size. Their attacks are triggered by the player's distance, so they no longer need to reach their designated patrol location before attacking.

**Verified by:** I ran the game and moved towards the slimes before they reached their designated locations. I checked that they attacked as soon as I entered their range.

**Went wrong:** Initially, the slimes moved too fast and only started attacking after reaching a separate designated area. I clarified that they should attack based on the player's distance, not wait until they reached that location.

## Asset Credits

- **Arslan Eren (Pixemith):** Free Pixel Art Nature Tileset 16×16 (Used for the pond, animated Trees and soil) – [https://arslaneren-dev.itch.io/free-pixel-art-nature-tileset-16x16](https://arslaneren-dev.itch.io/free-pixel-art-nature-tileset-16x16)
- **Ranitaya Studios:** Ranitaya's 50+ City Essential Assets Pack (Used for buildings, dustbins, litter, light poles, hydrant, trees, bushes ) – [https://ranitaya-studios.itch.io/ranitayas-city-essential](https://ranitaya-studios.itch.io/ranitayas-city-essential)
- **LAYAU_13:** Urban City Buildings – Pixel Art Top-Down Game Asset Pack (Used for buildings) – [https://layau.itch.io/urban-city-buildings-pixel-art-top-down-game-asset-pack](https://layau.itch.io/urban-city-buildings-pixel-art-top-down-game-asset-pack)
- **KARSIORI STUDIO:** Free Pixel Art Trash Pack - Animated (Used for the animated dumpster) – [https://karsiori.itch.io/free-pixel-art-trash-pack-animated](https://karsiori.itch.io/free-pixel-art-trash-pack-animated)
- **N3XUS:** N3XUS Starter FREE v1.1 (Used for acid slimes and pollution ghosts) - [https://samura133.itch.io/n3xus-starter-free](https://samura133.itch.io/n3xus-starter-free)
- **FreePixel.art:** Post-Apocalyptic Structures (Used for the polluted Industrial area) – [https://freepixel.art/browse/postapoc-structures/](https://freepixel.art/browse/postapoc-structures/)
- **Pixelwright Studio:** Top-Down Heroes – 12 Animated Pixel Characters (Used for the main playable character)– [https://pixelwrightstudio.itch.io/top-down-heroes](https://pixelwrightstudio.itch.io/top-down-heroes)
- **Vinish.dev:** Free 2D Game Assets – Pixel Power-Ups (Used for the three power-ups) – [https://vinish.dev/free-2d-game-assets/pixel-power-ups](https://vinish.dev/free-2d-game-assets/pixel-power-ups)
