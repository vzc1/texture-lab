package dev.stylevault;

import dev.stylevault.Sky.Data;
import java.awt.Color;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.UnaryOperator;

public final class Generator {
   private static final String SRC = "Built-in";
   static final Generator.Pal[] PALS = new Generator.Pal[]{
      new Generator.Pal("Lavender", 3811942, 10189792, 15590399),
      new Generator.Pal("Blossom", 7020872, 15893686, 16771571),
      new Generator.Pal("Ice", 1791088, 7655402, 15793663),
      new Generator.Pal("Ocean", 728924, 3108832, 12115199),
      new Generator.Pal("Aqua", 412234, 2083006, 13238260),
      new Generator.Pal("Mint", 1923651, 8381364, 15794167),
      new Generator.Pal("Emerald", 473115, 2076242, 11861956),
      new Generator.Pal("Toxic", 2044675, 9166875, 15990702),
      new Generator.Pal("Gold", 6173189, 15773214, 16774837),
      new Generator.Pal("Ember", 4853506, 15885851, 16769162),
      new Generator.Pal("Crimson", 3802128, 13705018, 16757676),
      new Generator.Pal("Rose Gold", 5909034, 14588554, 16772061),
      new Generator.Pal("Galaxy", 787748, 5514936, 15047679),
      new Generator.Pal("Midnight", 329231, 2304594, 8754139),
      new Generator.Pal("Blackout", 328966, 2171175, 7566207),
      new Generator.Pal("Snowfall", 8226710, 14015976, 16777215)
   };
   static final Generator.Fx[] FXS = new Generator.Fx[]{
      new Generator.Fx(
         "Rainbow",
         (t, u, v) -> 0xFF000000 | Color.HSBtoRGB((float)((u + v) / 2.0), (float)(0.75 - 0.45 * Math.max(0.0, t - 0.5) * 2.0), (float)(0.35 + 0.65 * t))
      ),
      new Generator.Fx("Sunset", (t, u, v) -> Img.shade(Img.lerp(-19641, -7722014, (1.0 - u + v) / 2.0), 0.35 + t * 0.95)),
      new Generator.Fx("Cotton Candy", (t, u, v) -> Img.shade(Img.lerp(-25899, -7939841, (u + v) / 2.0), 0.45 + t * 0.75)),
      new Generator.Fx("Fire & Ice", (t, u, v) -> Img.shade(u > v ? -11155201 : -42454, 0.35 + t * 0.9)),
      new Generator.Fx("Aurora", (t, u, v) -> Img.shade(Img.lerp(-13044320, -8766209, (Math.sin((u * 1.4 + v) * 5.0) + 1.0) / 2.0), 0.3 + t * 0.95))
   };
   private static final Generator.Pal VANILLA_LIKE = null;

   static Generator.Spot spot(Generator.Pal p) {
      return (t, u, v) -> p.at(t);
   }

   public static List<Style> styles(Slot s) {
      List<Style> out = new ArrayList<>();
      switch (s) {
         case SKY:
            skies(out);
            break;
         case CROSSHAIR:
            crosshairs(out);
            break;
         case GRASS:
            grass(out);
            break;
         case FIRE:
         case SOUL_FIRE:
            fires(s, out);
            break;
         default:
            for (Generator.Pal p : PALS) {
               out.add(tinted(s, p.name, spot(p)));
            }

            for (Generator.Fx f : FXS) {
               out.add(tinted(s, f.name, f.spot));
            }

            extras(s, out);
      }

      return out;
   }

   private static Style add(List<Style> out, Slot s, String name) {
      Style st = new Style("gen:" + s.name() + ":" + name, name, "Built-in", s);
      out.add(st);
      return st;
   }

   private static void put(Style st, String tex, UnaryOperator<Img> op) {
      st.files.put(Style.tex(tex), () -> op.apply(Vanilla.image(tex)).encode());

      try {
         byte[] meta = Vanilla.bytes("textures/" + tex + ".png.mcmeta");
         st.files.put(Style.tex(tex) + ".mcmeta", () -> meta);
      } catch (Exception var4) {
      }
   }

   private static Style tinted(Slot s, String name, Generator.Spot spot) {
      Style st = new Style("gen:" + s.name() + ":" + name, name, "Built-in", s);

      for (String t : s.textures) {
         if (wants(s, t)) {
            put(st, t, i -> tint(i, spot, s, t));
         }
      }

      return st;
   }

   private static boolean wants(Slot s, String t) {
      return switch (s) {
         case SWORDS, AXES, PICKAXES, SHOVELS, SPEARS -> t.startsWith("item/netherite") || t.startsWith("item/diamond") || t.startsWith("item/iron");
         case HEARTS -> t.contains("heart/full")
            || t.contains("heart/half")
            || t.contains("heart/absorbing")
            || t.contains("armor_full")
            || t.contains("armor_half")
            || t.contains("food_full")
            || t.contains("food_half");
         case SHIELD, OBSIDIAN, CRYING -> true;
         default -> true;
      };
   }

   static Img tint(Img in, Generator.Spot spot, Slot s, String tex) {
      Img o = in.copy();
      double lo = 1.0;
      double hi = 0.0;

      for (int c : in.px) {
         if (c >>> 24 > 8) {
            double l = Img.lum(c);
            lo = Math.min(lo, l);
            hi = Math.max(hi, l);
         }
      }

      double span = Math.max(0.08, hi - lo);

      boolean tool = switch (s) {
         case SWORDS, AXES, PICKAXES, SHOVELS, SPEARS, MACE, BOWS -> true;
         default -> false;
      };
      boolean netherite = tool && tex.contains("netherite");
      boolean gui = s == Slot.INVENTORY;
      int fh = Math.min(in.w, in.h);

      for (int y = 0; y < in.h; y++) {
         for (int x = 0; x < in.w; x++) {
            int cx = in.px[y * in.w + x];
            if (cx >>> 24 != 0 && (!tool || !wood(cx))) {
               double t = (Img.lum(cx) - lo) / span;
               if (gui) {
                  t = Img.lum(cx) * 0.92;
               } else {
                  t = 0.06 + t * 0.9;
               }

               if (netherite) {
                  t *= 0.78;
               }

               double u = (x + 0.5) / in.w;
               double v = (double)(y % fh) / fh;
               int n = spot.at(t, u, v);
               o.px[y * in.w + x] = cx & 0xFF000000 | n & 16777215;
            }
         }
      }

      return o;
   }

   private static boolean wood(int c) {
      float[] h = Color.RGBtoHSB(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, null);
      return h[0] > 0.05 && h[0] < 0.125 && h[1] > 0.38 && h[2] < 0.62;
   }

   private static void extras(Slot s, List<Style> out) {
      int[] few = new int[]{0, 1, 2, 9, 12, 15};
      switch (s) {
         case SWORDS:
         case AXES:
         case PICKAXES:
         case SHOVELS:
            Style s0 = add(out, s, "Short");

            for (String t : s.textures) {
               put(s0, t, ix -> shorten(ix));
            }

            for (int i : few) {
               Generator.Pal p = PALS[i];
               Style q = add(out, s, "Short " + p.name);

               for (String t : s.textures) {
                  if (wants(s, t)) {
                     put(q, t, im -> shorten(tint(im, spot(p), s, t)));
                  }
               }
            }

            ghosts(s, out, few);
         case SPEARS:
         case HEARTS:
         case BOWS:
         default:
            break;
         case SHIELD:
            for (int i : few) {
               Generator.Pal p = PALS[i];
               Style st = add(out, s, p.name + " frame");

               for (String t : s.textures) {
                  put(st, t, im -> frameShield(im, 0xFF000000 | p.mid));
               }
            }
            break;
         case OBSIDIAN:
         case CRYING:
         case ANCHOR:
         case GLOWSTONE:
         case DEEPSLATE:
         case STONE:
         case SNOW:
            for (int i : few) {
               Generator.Pal p = PALS[i];
               Style st = add(out, s, p.name + " outline");

               for (String tx : s.textures) {
                  put(
                     st, tx, im -> border(tint(im, spot(new Generator.Pal("", 526348, Img.shade(p.dark, 0.55) & 16777215, p.mid)), s, tx), 0xFF000000 | p.light)
                  );
               }
            }

            Style s1 = add(out, s, "Smooth");

            for (String tx : s.textures) {
               put(s1, tx, Generator::smooth);
            }
            break;
         case MACE:
         case TOTEM:
         case GAPS:
         case PEARLS:
         case XP:
            ghosts(s, out, few);
            if (s == Slot.TOTEM || s == Slot.PEARLS || s == Slot.GAPS) {
               Style st = add(out, s, "Tiny");
               put(st, (String)s.textures.get(0), ix -> {
                  Img o = new Img(ix.w * 2, ix.h * 2);
                  o.draw(ix, ix.w * 0.5, ix.h * 0.5, ix.w, ix.h);
                  return o;
               });
            }
            break;
         case CRYSTAL:
            crystal(out, "Frame only", VANILLA_LIKE, 1);
            crystal(out, "Core only", VANILLA_LIKE, 2);

            for (int i : few) {
               crystal(out, PALS[i].name + " frame", PALS[i], 1);
            }

            for (int i : few) {
               crystal(out, PALS[i].name + " core", PALS[i], 2);
            }
            break;
         case COBWEB:
            for (Generator.Pal p : PALS) {
               Style st = add(out, s, p.name + " outline");
               st.files.put(Style.tex("block/cobweb"), () -> border(new Img(16, 16), 0xFF000000 | p.mid).encode());
               st.files
                  .put(
                     "minecraft/models/block/cobweb.json",
                     () -> "{\"parent\":\"minecraft:block/cube_all\",\"textures\":{\"all\":\"minecraft:block/cobweb\"}}".getBytes(StandardCharsets.UTF_8)
                  );
            }
            break;
         case HOTBAR:
            for (int i : few) {
               Generator.Pal p = PALS[i];
               Style st = add(out, s, p.name + " clear");

               for (String t : s.textures) {
                  put(st, t, im -> !t.contains("experience") && !t.contains("selection") ? clearBar(im, p) : tint(im, spot(p), s, t));
               }
            }
            break;
         case INVENTORY:
            for (int i : few) {
               Generator.Pal p = PALS[i];
               Style st = add(out, s, p.name + " glass");

               for (String t : s.textures) {
                  put(st, t, im -> glass(im, p));
               }
            }
      }
   }

   private static void ghosts(Slot s, List<Style> out, int[] few) {
      for (int i : few) {
         Generator.Pal p = PALS[i];
         Style st = add(out, s, p.name + " outline");

         for (String t : s.textures) {
            if (wants(s, t) && !t.startsWith("entity/")) {
               put(st, t, im -> silhouette(im, 0xFF000000 | p.mid));
            }
         }
      }
   }

   private static void crystal(List<Style> out, String name, Generator.Pal p, int mode) {
      Style st = add(out, Slot.CRYSTAL, name);
      String t = (String)Slot.CRYSTAL.textures.get(0);
      put(st, t, im -> {
         Img o = p == null ? im.copy() : tint(im, spot(p), Slot.CRYSTAL, t);
         int k = o.w / 64;
         int f = 8 * k;

         for (int y = 0; y < 16 * k; y++) {
            for (int x = 0; x < 64 * k; x++) {
               boolean glassPart = x < 32 * k;
               int fx = x % f;
               int fy = y % f;
               boolean edge = fx < k || fy < k || fx >= f - k || fy >= f - k;
               if (mode == 2 ? glassPart : glassPart && !edge) {
                  o.px[y * o.w + x] = 0;
               }
            }
         }

         return o;
      });
   }

   static Img border(Img i, int c) {
      Img o = i.copy();
      int fh = i.h > i.w ? i.w : i.h;
      int k = Math.max(1, i.w / 16);

      for (int y = 0; y < i.h; y++) {
         for (int x = 0; x < i.w; x++) {
            int fy = y % fh;
            if (x < k || x >= i.w - k || fy < k || fy >= fh - k) {
               o.px[y * i.w + x] = c;
            }
         }
      }

      return o;
   }

   private static Img smooth(Img i) {
      Img o = i.copy();
      int fh = i.h > i.w ? i.w : i.h;

      for (int y = 0; y < i.h; y++) {
         for (int x = 0; x < i.w; x++) {
            int base = y / fh * fh;
            int r = 0;
            int g = 0;
            int b = 0;
            int n = 0;

            for (int dy = -3; dy <= 3; dy++) {
               for (int dx = -3; dx <= 3; dx++) {
                  int c = i.px[(base + Math.floorMod(y - base + dy, fh)) * i.w + Math.floorMod(x + dx, i.w)];
                  r += c >> 16 & 0xFF;
                  g += c >> 8 & 0xFF;
                  b += c & 0xFF;
                  n++;
               }
            }

            int soft = r / n << 16 | g / n << 8 | b / n;
            o.px[y * i.w + x] = i.px[y * i.w + x] & 0xFF000000 | Img.lerp(soft, i.px[y * i.w + x] & 16777215, 0.22) & 16777215;
         }
      }

      return o;
   }

   private static Img shorten(Img i) {
      Img o = new Img(i.w * 2, i.h * 2);
      double s = 1.4;
      o.draw(i, i.w * 0.1, i.h * (2.0 - s) - i.h * 0.1, i.w * s, i.h * s);
      return o;
   }

   private static Img silhouette(Img i, int c) {
      Img o = new Img(i.w, i.h);
      int fh = i.h > i.w ? i.w : i.h;

      for (int y = 0; y < i.h; y++) {
         for (int x = 0; x < i.w; x++) {
            if (i.get(x, y) >>> 24 >= 32) {
               int fy = y % fh;
               boolean edge = i.get(x - 1, y) >>> 24 < 32
                  || i.get(x + 1, y) >>> 24 < 32
                  || fy == 0
                  || fy == fh - 1
                  || i.get(x, y - 1) >>> 24 < 32
                  || i.get(x, y + 1) >>> 24 < 32;
               if (edge) {
                  o.set(x, y, c);
               }
            }
         }
      }

      return o;
   }

   private static Img frameShield(Img i, int c) {
      Img o = i.copy();
      int k = i.w / 64;

      for (int[] r : new int[][]{{1, 1}, {14, 1}}) {
         o.rect(r[0] * k, r[1] * k, 12 * k, 22 * k, 0);
         o.rect(r[0] * k, r[1] * k, 12 * k, k, c);
         o.rect(r[0] * k, (r[1] + 21) * k, 12 * k, k, c);
         o.rect(r[0] * k, r[1] * k, k, 22 * k, c);
         o.rect((r[0] + 11) * k, r[1] * k, k, 22 * k, c);
      }

      return o;
   }

   private static Img clearBar(Img i, Generator.Pal p) {
      Img o = new Img(i.w, i.h);

      for (int y = 0; y < i.h; y++) {
         for (int x = 0; x < i.w; x++) {
            if (i.get(x, y) >>> 24 != 0) {
               boolean edge = i.get(x - 1, y) >>> 24 == 0 || i.get(x + 1, y) >>> 24 == 0 || i.get(x, y - 1) >>> 24 == 0 || i.get(x, y + 1) >>> 24 == 0;
               boolean cell = i.w > 100 && (x - 1) % 20 == 0;
               o.set(x, y, edge ? 0xFF000000 | p.mid : (cell ? -2147483648 | p.mid : 805306368 | p.dark));
            }
         }
      }

      return o;
   }

   private static Img glass(Img i, Generator.Pal p) {
      Img o = i.copy();

      for (int k = 0; k < o.px.length; k++) {
         int c = o.px[k];
         if (c >>> 24 != 0) {
            int r = c >> 16 & 0xFF;
            int g = c >> 8 & 0xFF;
            int b = c & 0xFF;
            if (Math.abs(r - g) <= 6 && Math.abs(g - b) <= 6) {
               if (r >= 192 && r <= 204) {
                  o.px[k] = 1879048192 | p.light & 16777215;
               } else if (r >= 134 && r <= 144) {
                  o.px[k] = 1610612736 | p.dark & 16777215;
               } else {
                  o.px[k] = c & 0xFF000000 | p.at(Img.lum(c)) & 16777215;
               }
            }
         }
      }

      return o;
   }

   private static void fires(Slot s, List<Style> out) {
      for (double[] v : new double[][]{{0.7}, {0.5}, {0.3}}) {
         Style st = add(out, s, v[0] > 0.6 ? "Low" : (v[0] > 0.4 ? "Lower" : "Ultra low"));

         for (String t : s.textures) {
            put(st, t, i -> low(i, v[0]));
         }
      }

      for (Generator.Pal p : PALS) {
         out.add(tinted(s, p.name, spot(p)));
      }

      for (Generator.Fx f : FXS) {
         out.add(tinted(s, f.name, f.spot));
      }

      for (Generator.Pal p : PALS) {
         Style st = add(out, s, "Low " + p.name);

         for (String t : s.textures) {
            put(st, t, i -> low(tint(i, spot(p), s, t), 0.6));
         }
      }
   }

   private static Img low(Img i, double keep) {
      Img o = new Img(i.w, i.h);
      int f = i.w;
      int drop = (int)Math.round(f * (1.0 - keep));

      for (int y = 0; y < i.h; y++) {
         if (y % f >= drop) {
            System.arraycopy(i.px, (y - drop) * i.w, o.px, y * i.w, i.w);
         }
      }

      return o;
   }

   private static void grass(List<Style> out) {
      Object[] c = new Object[]{
         "Lush",
         5034295,
         "Dark Forest",
         1989410,
         "Lime",
         10940458,
         "Autumn",
         14255915,
         "Dry",
         14074474,
         "Lavender",
         11111403,
         "Blossom",
         16027582,
         "Ice",
         9430261,
         "Ocean",
         3108832,
         "Aqua",
         2478276,
         "Mint",
         10219720,
         "Crimson",
         12723259,
         "Ember",
         15885851,
         "Gold",
         16105518,
         "Galaxy",
         5514936,
         "Midnight",
         2831459,
         "Blackout",
         2763312,
         "Snowfall",
         16777215
      };

      for (int i = 0; i < c.length; i += 2) {
         int col = 0xFF000000 | (Integer)c[i + 1];
         Style st = add(out, Slot.GRASS, (String)c[i]);
         st.files.put(Style.tex("colormap/grass"), () -> new Img(256, 256).fill(col).encode());
      }
   }

   private static void crosshairs(List<Style> out) {
      String[][] shapes = new String[][]{
         {"Dot", ".......|.......|.......|...#...|.......|.......|......."},
         {"Big dot", ".......|.......|..###..|..###..|..###..|.......|......."},
         {"Small plus", ".......|.......|...#...|..###..|...#...|.......|......."},
         {"Gap cross", "...#...|...#...|.......|##...##|.......|...#...|...#..."},
         {"Gap cross + dot", "...#...|...#...|.......|##.#.##|.......|...#...|...#..."},
         {"X", "#.....#|.#...#.|..#.#..|...#...|..#.#..|.#...#.|#.....#"},
         {"Small X", ".......|.......|..#.#..|...#...|..#.#..|.......|......."},
         {"Circle", "..###..|.#...#.|#.....#|#.....#|#.....#|.#...#.|..###.."},
         {"Circle dot", "..###..|.#...#.|#.....#|#..#..#|#.....#|.#...#.|..###.."},
         {"Diamond", "...#...|..#.#..|.#...#.|#.....#|.#...#.|..#.#..|...#..."},
         {"Square", "#######|#.....#|#.....#|#.....#|#.....#|#.....#|#######"},
         {"Brackets", "##...##|#.....#|.......|...#...|.......|#.....#|##...##"},
         {"T-shape", ".......|.......|.......|##.#.##|.......|...#...|...#..."},
         {"Arrow", ".......|.......|...#...|..#.#..|.#...#.|.......|......."}
      };

      for (String[] sh : shapes) {
         Style st = add(out, Slot.CROSSHAIR, sh[0]);
         String[] rows = sh[1].split("\\|");
         st.files.put(Style.tex("gui/sprites/hud/crosshair"), () -> {
            Img o = new Img(15, 15);

            for (int y = 0; y < 7; y++) {
               for (int x = 0; x < 7; x++) {
                  if (rows[y].charAt(x) == '#') {
                     o.set(x + 4, y + 4, -1);
                  }
               }
            }

            return o.encode();
         });
      }
   }

   private static void skies(List<Style> out) {
      sky(out, "Starry Night", 329242, 1844048, 460822, 1.0, 0.0, 0, 0, 0, 0, 0.0, 0);
      sky(out, "Spectral", 1189470, 16757854, 1317424, 0.5, 0.55, 7307176, 1, 16769696, 0, 0.0, 0);
      sky(out, "Galaxy", 721698, 4593786, 656408, 1.4, 0.8, 9060320, 0, 0, 0, 0.0, 0);
      sky(out, "Aurora", 199452, 735813, 266266, 0.9, 0.0, 0, 0, 0, 3997608, 0.12, 331028);
      sky(out, "Violet Aurora", 656416, 3412830, 656918, 0.9, 0.0, 0, 0, 0, 11820287, 0.12, 525327);
      sky(out, "Cherry Sunset", 5974662, 16752309, 3808588, 0.1, 0.7, 16761816, 1, 16773336, 0, 0.1, 3808588);
      sky(out, "Crimson Dusk", 2753810, 14893103, 1442826, 0.3, 0.6, 8000548, 1, 16761466, 0, 0.14, 1311754);
      sky(out, "Retro Wave", 1180730, 16727450, 721440, 0.8, 0.0, 0, 3, 16765500, 0, 0.13, 1442612);
      sky(out, "Red Synth", 7996960, 16726586, 2753040, 0.0, 0.0, 0, 3, 16767306, 0, 0.16, 2753040);
      sky(out, "Blue Desert", 726584, 15875186, 726584, 0.5, 0.0, 0, 0, 0, 0, 0.17, 1253453);
      sky(out, "Daydream", 6000624, 16373746, 13088496, 0.0, 0.8, 16777215, 1, 16777215, 0, 0.0, 0);
      sky(out, "Cloudy Sea", 4100024, 14218218, 2781062, 0.0, 1.0, 16777215, 1, 16777200, 0, 0.0, 0);
      sky(out, "Lavender Haze", 6970024, 14271221, 4930684, 0.15, 0.7, 15457535, 2, 16777215, 0, 0.13, 5917326);
      sky(out, "Golden Hour", 4157352, 16762460, 8014370, 0.0, 0.75, 16769966, 1, 16775119, 0, 0.1, 5912344);
      sky(out, "Clear Blue", 2451160, 11131135, 6067144, 0.0, 0.0, 0, 1, 16777215, 0, 0.0, 0);
      sky(out, "Overcast", 5923438, 11844806, 4870232, 0.0, 1.2, 14212579, 0, 0, 0, 0.0, 0);
      sky(out, "Moonlit", 396319, 2835048, 395798, 0.8, 0.5, 3953792, 2, 15988479, 0, 0.15, 330002);
      sky(out, "Toxic Storm", 793093, 8372762, 659972, 0.0, 1.1, 3495438, 0, 0, 0, 0.1, 462083);
      sky(out, "Emberfall", 1312003, 16742943, 1180674, 0.3, 1.0, 6036490, 0, 0, 0, 0.16, 852738);
      sky(out, "Frost", 10474738, 16777215, 13363447, 0.0, 0.6, 16777215, 1, 16777215, 0, 0.16, 12180976);
      sky(out, "Void", 0, 657935, 0, 0.35, 0.0, 0, 0, 0, 0, 0.0, 0);
      sky(out, "Mint Morning", 2795419, 15138793, 6275752, 0.0, 0.65, 16777215, 1, 16777192, 0, 0.1, 3906696);
   }

   private static void sky(
      List<Style> out,
      String name,
      int zen,
      int hor,
      int below,
      double stars,
      double clouds,
      int cloudC,
      int body,
      int bodyC,
      int aurora,
      double hills,
      int hillC
   ) {
      Style st = add(out, Slot.SKY, name);
      int z = 0xFF000000 | zen;
      int h = 0xFF000000 | hor;
      int b = 0xFF000000 | below;
      long seed = name.hashCode();
      st.sky = face -> {
         Generator.Noise n = new Generator.Noise(seed);
         return Data.paint(face, (x, y, zz) -> {
            int c = y >= 0.0 ? Img.lerp(h, z, Math.pow(y, 0.55)) : Img.lerp(h, b, Math.min(1.0, Math.pow(-y, 0.5) * 1.5));
            double az = Math.atan2(x, -zz);
            if (aurora != 0 && y > 0.05) {
               double band = n.fbm(Math.cos(az) * 2.2, Math.sin(az) * 2.2, y * 0.6);
               double ray = 0.65 + 0.35 * n.at(Math.cos(az) * 22.0, Math.sin(az) * 22.0, 3.0);
               double k = Math.max(0.0, 1.0 - Math.abs(band - 0.5) * 9.0) * Math.exp(-Math.pow((y - 0.4) * 2.6, 2.0)) * ray;
               c = Img.lerp(c, 0xFF000000 | aurora, Math.min(0.85, k * 1.3));
            }

            if (stars > 0.0 && y > -0.05) {
               double g = 90.0;
               double sx = Math.floor(x * g);
               double sy = Math.floor(y * g);
               double sz = Math.floor(zz * g);
               double r = n.hash((int)sx, (int)sy, (int)sz);
               if (r > 1.0 - 0.012 * stars) {
                  double dx = x * g - sx - 0.5;
                  double dy = y * g - sy - 0.5;
                  double dz = zz * g - sz - 0.5;
                  double k = Math.max(0.0, 1.0 - (dx * dx + dy * dy + dz * dz) * 7.0) * Math.min(1.0, y * 5.0 + 0.3);
                  c = Img.lerp(c, -1, k * (0.4 + 0.6 * n.hash((int)sz, (int)sx, 7)));
               }
            }

            if (body != 0) {
               double by = body == 3 ? 0.2 : (body == 2 ? 0.42 : 0.14);
               double len = Math.sqrt(1.0 + by * by);
               double dot = (-zz + y * by) / len;
               double ang = Math.acos(Math.min(1.0, dot));
               double rad = body == 3 ? 0.26 : (body == 2 ? 0.075 : 0.06);
               int bc = 0xFF000000 | bodyC;
               if (body != 3) {
                  c = Img.lerp(c, bc, Math.exp(-ang * (body == 2 ? 9 : 5)) * 0.7);
               }

               if (ang < rad) {
                  double rel = (y - by) / rad;
                  if (body == 3) {
                     if (rel > -0.1 || Math.floorMod((int)Math.floor(rel * 14.0), 2) == 0) {
                        c = Img.lerp(-53624, bc, (rel + 1.0) / 2.0);
                     }
                  } else if (body == 2) {
                     c = Img.shade(bc, 0.82 + 0.25 * n.fbm(x * 30.0, y * 30.0, zz * 30.0));
                  } else {
                     c = bc;
                  }
               }
            }

            if (clouds > 0.0 && y > -0.35) {
               double q = Math.abs(y) + 0.16;
               double f = n.fbm(x / q * 1.15, zz / q * 1.15, 4.2);
               double k = Math.max(0.0, Math.min(1.0, (f - (0.72 - clouds * 0.24)) * 4.5)) * Math.min(1.0, Math.abs(y) * 7.0);
               if (y < 0.0) {
                  k *= Math.max(0.0, 1.0 + y * 3.0) * 0.6;
               }

               int cc = Img.lerp(0xFF000000 | cloudC, h, Math.max(0.0, 0.55 - Math.abs(y)));
               c = Img.lerp(c, Img.shade(cc, 0.8 + f * 0.35), k * 0.85);
            }

            if (hills > 0.0) {
               double r1 = hills * (0.35 + n.fbm(Math.cos(az) * 1.8, Math.sin(az) * 1.8, 9.0)) - 0.03;
               double r2 = hills * 0.65 * (0.3 + n.fbm(Math.cos(az) * 3.4, Math.sin(az) * 3.4, 21.0)) - 0.03;
               int hc = 0xFF000000 | hillC;
               if (y < r1) {
                  c = Img.lerp(hc, h, 0.32);
               }

               if (y < r2) {
                  c = hc;
               }

               if (y < -0.05) {
                  c = Img.lerp(c, b, Math.min(1.0, (-y - 0.05) * 3.0));
               }
            }

            return c;
         });
      };
   }

   record Fx(String name, Generator.Spot spot) {
   }

   static final class Noise {
      private final int seed;

      Noise(long s) {
         this.seed = new Random(s).nextInt();
      }

      double hash(int x, int y, int z) {
         int h = this.seed ^ x * 374761393 ^ y * 668265263 ^ z * 1274126177;
         h = (h ^ h >>> 13) * 1103515245;
         h ^= h >>> 16;
         h *= 1540483477;
         h ^= h >>> 15;
         return (h & 2147483647) / 2.147483647E9;
      }

      double at(double x, double y, double z) {
         int xi = (int)Math.floor(x);
         int yi = (int)Math.floor(y);
         int zi = (int)Math.floor(z);
         double u = s(x - xi);
         double v = s(y - yi);
         double w = s(z - zi);
         double r = 0.0;

         for (int i = 0; i < 8; i++) {
            r += this.hash(xi + (i & 1), yi + (i >> 1 & 1), zi + (i >> 2))
               * ((i & 1) == 1 ? u : 1.0 - u)
               * ((i >> 1 & 1) == 1 ? v : 1.0 - v)
               * (i >> 2 == 1 ? w : 1.0 - w);
         }

         return r;
      }

      double fbm(double x, double y, double z) {
         double a = 0.5;
         double t = 0.0;
         double n = 0.0;

         for (int i = 0; i < 5; i++) {
            t += a * this.at(x, y, z);
            n += a;
            a *= 0.5;
            x = x * 2.03 + 11.0;
            y = y * 2.03 + 5.0;
            z = z * 2.03 + 3.0;
         }

         return t / n;
      }

      private static double s(double t) {
         return t * t * (3.0 - 2.0 * t);
      }
   }

   record Pal(String name, int dark, int mid, int light) {
      int at(double t) {
         return t < 0.5
            ? Img.lerp(0xFF000000 | this.dark, 0xFF000000 | this.mid, t * 2.0)
            : Img.lerp(0xFF000000 | this.mid, 0xFF000000 | this.light, t * 2.0 - 1.0);
      }
   }

   interface Spot {
      int at(double var1, double var3, double var5);
   }
}
