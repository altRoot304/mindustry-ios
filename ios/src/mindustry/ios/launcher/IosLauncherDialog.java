package mindustry.ios.launcher;

import arc.*;
import arc.Input.*;
import arc.util.Http;
import arc.util.Http.HttpResponse;
import arc.files.*;
import arc.func.*;
import arc.graphics.*;
import arc.scene.style.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.*;
import mindustry.core.Version;
import mindustry.ui.dialogs.BaseDialog;
import mindustry.gen.*;
import mindustry.ui.Styles;
import mindustry.graphics.*;
import mindustry.ui.FileChooser;
import mindustry.ui.FileChooser.*;
import mindustry.ui.fragments.MenuFragment.*;

import java.text.*;
import java.util.Date;

import static mindustry.Vars.*;

/**
 * iOS port: in-game launcher screen shown before the main menu.
 * Provides file-level management for saves, mods and maps, plus storage info.
 * All original game features are untouched; this is purely an additional layer.
 */
public class IosLauncherDialog{
    private static final String enabledKey = "ioslauncher-enabled";
    private static final DateFormat dateFormat = new SimpleDateFormat("MM-dd HH:mm");
    private static final DateFormat backupFormat = new SimpleDateFormat("yyyyMMdd-HHmmss");

    private static boolean shown;
    private static int page;
    /** max rows rendered per file list; keeps UI tree small for large collections */
    private static final int initialListLimit = 60;
    private static int listLimit = initialListLimit;
    private static Table root, content;

    private static final String[] pageNames = {"Saves", "Mods", "Maps", "Schematics", "Info"};

    //region lifecycle

    public static boolean isEnabled(){
        return Core.settings.getBool(enabledKey, true);
    }

    /** Called after the game has loaded; shows the launcher unless disabled. */
    public static void maybeShow(){
        if(!shown && isEnabled()){
            Core.app.post(IosLauncherDialog::show);
        }
    }

    /** Toggled by the main menu button. */
    public static void toggle(){
        if(shown){
            hide();
        }else{
            show();
        }
    }

    public static void show(){
        if(shown){
            rebuild();
            return;
        }
        shown = true;
        page = 0;
        build();
        Core.scene.add(root);
    }

    public static void hide(){
        if(root != null){
            root.remove();
        }
        //drop all static references so the entire UI tree can be garbage collected
        //after the game starts - the launcher keeps zero persistent allocation.
        root = null;
        content = null;
        shown = false;
        listLimit = initialListLimit;
    }

    //endregion

    //region ui build

    private static void build(){
        root = new Table(t -> {
            //dim background
            t.image(Tex.whiteui, new Color(0, 0, 0, 0.85f)).grow();
            t.row();

            t.table(main -> {
                main.top().table(head -> {
                    head.table(title -> {
                        title.add("Mindustry Launcher").fontScale(1.1f).pad(6f);
                        title.label(() -> "v" + Version.buildString()).color(Pal.gray).padRight(8f);
                    }).left().growX();

                    head.button(b -> {
                        b.image(Icon.play).scaling(Scaling.fit);
                        b.add(" Launch Game").fontScale(1.1f);
                    }, Styles.flatTogglet, IosLauncherDialog::hide).pad(6f).minWidth(200f).height(70f);
                }).growX().row();
            }).growX().top().pad(10f).row();

            t.table(tabs -> {
                for(int i = 0; i < pageNames.length; i++){
                    int idx = i;
                    TextButton b = tabs.button(pageNames[i], Styles.flatToggleMenut, () -> {
                        page = idx;
                        rebuild();
                    }).growX().height(64f).get();
                    b.setChecked(page == idx);
                    tabs.update(() -> b.setChecked(page == idx));
                }
            }).growX().pad(10f).row();

            t.pane(st -> content = st).grow().pad(10f).row();
        });

        root.setFillParent(true);
        rebuild();
    }

    private static void rebuild(){
        if(content == null) return;
        content.clearChildren();
        content.top().left().defaults().growX().left();
        switch(page){
            case 0 -> buildSaves();
            case 1 -> buildMods();
            case 2 -> buildMaps();
            case 3 -> buildSchems();
            case 4 -> buildInfo();
        }
    }

    //endregion

    //region saves

    private static void buildSaves(){
        Fi dir = saveDirectory;
        content.add(section("Save Files (" + countFiles(dir, "msav") + ")")).row();
        content.button(b -> {
            b.image(Icon.add);
            b.add(" Import Save (.msav)");
        }, Styles.cleart, () -> importTo(dir, "msav")).pad(6f).height(56f).growX().row();

        Fi[] saves = listFiles(dir, "msav");
        if(saves.length == 0){
            content.add(gray("No saves yet. Start a game to manage saves here.")).row();
        }
        renderList(saves, f -> fileRow(f, true));

        content.row();
        content.add(section("Backups (" + countFiles(backupsDir(), "msav") + ")")).padTop(16f).row();
        content.button(b -> b.add(" Backup All Saves"), Styles.cleart, () -> {
            Fi[] all = listFiles(dir, "msav");
            if(all.length == 0){
                ui.showInfo("No saves to back up.");
                return;
            }
            for(Fi f : all){
                backupSave(f);
            }
            ui.showInfo("Backed up " + all.length + " save(s).");
            rebuild();
        }).pad(6f).height(56f).row();

        Fi[] backups = listFiles(backupsDir(), "msav");
        if(backups.length == 0){
            content.add(gray("Backups are stored in backups/ inside the data directory for recovery.")).row();
        }
        renderList(backups, IosLauncherDialog::backupRow);
    }

    private static Table fileRow(Fi f, boolean isSave){
        Table row = new Table(Tex.pane);
        row.table(info -> {
            info.add(f.nameWithoutExtension()).left().growX().wrap();
            info.add(gray(sizeText(f) + " · " + dateText(f))).right().color(Pal.gray).padLeft(8f);
        }).growX();

        if(isSave){
            row.button(Icon.pencil, Styles.clearNonei, () -> renameFile(f, dirOf(f)))
                .size(52f).tooltip("Rename");
            row.button(Icon.download, Styles.clearNonei, () -> {
                backupSave(f);
                ui.showInfo("Backed up.");
                rebuild();
            }).size(52f).tooltip("Backup");
        }
        row.button(Icon.upload, Styles.clearNonei, () -> share(f))
            .size(52f).tooltip("Export / Share");
        row.button(Icon.trash, Styles.clearNonei, () -> {
            ui.showConfirm("@confirm", "Delete " + f.nameWithoutExtension() + "?", () -> {
                f.delete();
                rebuild();
            });
        }).size(52f).tooltip("Delete");
        return row;
    }

    private static Table backupRow(Fi f){
        Table row = new Table(Tex.pane);
        row.table(info -> {
            info.add("[gray]Backup[/gray] " + restoreName(f)).left().growX().wrap();
            info.add(gray(sizeText(f) + " · " + dateText(f))).right().color(Pal.gray).padLeft(8f);
        }).growX();
        row.button(Icon.upload, Styles.clearNonei, () -> share(f)).size(52f).tooltip("Export");
        row.button(Icon.refresh, Styles.clearNonei, () -> {
            Fi target = saveDirectory.child(restoreName(f));
            ui.showConfirm("@confirm", "Overwrite save " + target.nameWithoutExtension() + " with this backup?", () -> {
                try{
                    f.copyTo(target);
                    ui.showInfo("Restored.");
                    rebuild();
                }catch(Throwable t){
                    ui.showException(t);
                }
            });
        }).size(52f).tooltip("Restore to this save");
        row.button(Icon.trash, Styles.clearNonei, () -> {
            ui.showConfirm("@confirm", "Delete this backup?", () -> {
                f.delete();
                rebuild();
            });
        }).size(52f).tooltip("Delete backup");
        return row;
    }

    private static void backupSave(Fi f){
        try{
            backupsDir().mkdirs();
            String stamp = backupFormat.format(new Date());
            f.copyTo(backupsDir().child(f.nameWithoutExtension() + "." + stamp + ".msav"));
        }catch(Throwable t){
            ui.showException(t);
        }
    }

    /** name.20261115-183000 -> name */
    private static String restoreName(Fi backup){
        String name = backup.nameWithoutExtension(); // e.g. "slot1.20261115-183000"
        int idx = name.lastIndexOf('.');
        if(idx > 0 && name.length() - idx == 16 && name.matches(".*\\d{8}-\\d{6}$")){
            return name.substring(0, idx);
        }
        return name;
    }

    private static Fi backupsDir(){
        return dataDirectory.child("backups/");
    }

    private static void renameFile(Fi f, Fi dir){
        TextInput input = new TextInput();
        input.title = "Rename";
        input.text = f.nameWithoutExtension();
        input.accepted = name -> {
            if(name.isEmpty()) return;
            Fi target = dir.child(name + "." + f.extension());
            if(target.exists()){
                ui.showInfo("A file with that name already exists.");
                return;
            }
            try{
                f.copyTo(target);
                f.delete();
                rebuild();
            }catch(Throwable t){
                ui.showException(t);
            }
        };
        Core.input.getTextInput(input);
    }

    //endregion

    //region mods

    private static void buildMods(){
        content.add(section("Mod Files (" + countModFiles() + ")")).row();
        content.button(b -> {
            b.image(Icon.add);
            b.add(" Import Mod (.zip / .jar)");
        }, Styles.cleart, () -> importTo(modDirectory, "zip", "jar")).pad(6f).height(56f).growX().row();

        content.add(gray("Restart the game after enabling/disabling mods. Java mods must be bundled at build time.")).row();

        Fi[] mods = listFiles(modDirectory, "zip", "jar");
        if(mods.length == 0){
            content.add(gray("No mod files yet.")).row();
        }
        renderList(mods, IosLauncherDialog::modRow);
    }

    private static void buildSchems(){
        content.add(section("Schematics (" + countFiles(schematicDirectory, "msch", "mschx") + ")")).row();
        content.button(b -> {
            b.image(Icon.add);
            b.add(" Import Schematic (.msch / .mschx)");
        }, Styles.cleart, () -> importTo(schematicDirectory, "msch", "mschx")).pad(6f).height(56f).growX().row();

        Fi[] schems = listFiles(schematicDirectory, "msch", "mschx");
        if(schems.length == 0){
            content.add(gray("No custom schematics yet. Create them in-game or import from another device.")).row();
        }
        for(Fi f : schems){
            content.add(fileRow(f, false)).row();
        }
    }

    private static Table modRow(Fi f){
        String fileName = f.nameWithoutExtension();
        //the game keys enabled-state by the name inside mod.json/mod.hjson, not the file name
        String metaName = modMetaName(f);
        Table row = new Table(Tex.pane);
        row.table(info -> {
            info.add(fileName).left().growX().wrap();
            info.add(gray(sizeText(f) + (metaName.equals(fileName) ? "" : " · id: " + metaName))).right().color(Pal.gray).padLeft(8f);
        }).growX();

        CheckBox box = new CheckBox("Enabled");
        box.setProgrammaticChangeEvents(false);
        box.setChecked(Core.settings.getBool("mod-" + metaName + "-enabled", true));
        box.changed(() -> {
            Core.settings.put("mod-" + metaName + "-enabled", box.isChecked());
            ui.showInfo("Saved. Restart the game to apply.");
        });
        row.add(box).padLeft(6f);

        row.button(Icon.upload, Styles.clearNonei, () -> share(f)).size(52f).tooltip("Export");
        row.button(Icon.trash, Styles.clearNonei, () -> {
            ui.showConfirm("@confirm", "Delete mod " + fileName + "?", () -> {
                f.delete();
                rebuild();
            });
        }).size(52f).tooltip("Delete");
        return row;
    }

    //endregion

    //region maps

    private static void buildMaps(){
        content.add(section("Custom Maps (" + countFiles(customMapDirectory, "msav") + ")")).row();
        content.button(b -> {
            b.image(Icon.add);
            b.add(" Import Map (.msav)");
        }, Styles.cleart, () -> importTo(customMapDirectory, "msav")).pad(6f).height(56f).growX().row();

        Fi[] maps = listFiles(customMapDirectory, "msav");
        if(maps.length == 0){
            content.add(gray("No custom maps yet. Create them in the editor or import from another device.")).row();
        }
        renderList(maps, f -> fileRow(f, false));
    }

    //endregion

    //region info

    private static void buildInfo(){
        content.add(section("Info")).row();
        content.table(g -> {
            g.left();
            g.add("Game Version").left().growX();
            g.add("[gray]" + Version.buildString() + "[/gray]").right().row();
            g.add("Heap Usage").left().growX();
            g.add("[gray]" + formatSize(Core.app.getJavaHeap()) + "[/gray]").right().row();
            g.add("Data Directory").left().growX();
            g.add("[gray]" + shortPath(dataDirectory) + "[/gray]").right().row();
        }).pad(6f).growX().row();

        content.add(section("Storage Usage")).padTop(14f).row();
        content.table(g -> {
            g.left();
            dirStat(g, "Saves", saveDirectory);
            dirStat(g, "Mods", modDirectory);
            dirStat(g, "Maps", customMapDirectory);
            dirStat(g, "Schematics", schematicDirectory);
            dirStat(g, "Backups", backupsDir());
        }).pad(6f).growX().row();

        content.add(section("Maintenance")).padTop(14f).row();
        content.table(g -> {
            g.button(b -> {
                b.image(Icon.trash);
                b.add(" Clear Temp Cache");
            }, Styles.cleart, () -> {
                ui.showConfirm("@confirm", "Clear temporary files and map preview cache?", () -> {
                    deleteContents(tmpDirectory);
                    deleteContents(mapPreviewDirectory);
                    deleteContents(dataDirectory.child("assetCache"));
                    ui.showInfo("Cleared.");
                    rebuild();
                });
            }).growX().height(56f).pad(4f);
        }).growX().row();

        content.table(g -> {
            CheckBox box = new CheckBox("Skip launcher and enter the game directly next time");
            box.setProgrammaticChangeEvents(false);
            box.setChecked(!isEnabled());
            box.changed(() -> Core.settings.put(enabledKey, !box.isChecked()));
            g.add(box).left().pad(10f);
        }).pad(6f).growX().row();

        content.add(gray("Launcher provided by the Mindustry iOS port project. All game features remain unchanged.")).pad(10f).row();
    }

    private static void dirStat(Table g, String name, Fi dir){
        long[] stat = dirStat(dir);
        g.add(name).left().growX();
        g.add("[gray]" + stat[0] + " file(s) · " + formatSize(stat[1]) + "[/gray]").right().row();
    }

    //endregion

    /** renders at most listLimit rows, with a "show all" expansion button */
    private static void renderList(Fi[] files, Func<Fi, Table> rowBuilder){
        int limit = Math.min(files.length, listLimit);
        for(int i = 0; i < limit; i++){
            content.add(rowBuilder.get(files[i])).row();
        }
        if(files.length > limit){
            content.button("Show all " + files.length + " items", () -> {
                listLimit = Integer.MAX_VALUE;
                rebuild();
            }).pad(8f).height(52f).growX().row();
        }
    }

    /** extracts the most recent error line from the run log, for quick diagnosis */
    private static String lastErrorLine(){
        try{
            Fi logFile = dataDirectory.child("last_log.txt");
            if(!logFile.exists()) return "[lightgray](No log)[]";
            byte[] all = logFile.readBytes();
            String tail = new String(all, Math.max(0, all.length - 64 * 1024), Math.min(all.length, 64 * 1024), java.nio.charset.StandardCharsets.UTF_8);
            String[] lines = tail.split("\n");
            for(int i = lines.length - 1; i >= 0; i--){
                String l = lines[i].trim();
                if(l.startsWith("[E]") || l.startsWith("[W]")){
                    return "[scarlet]" + (l.length() > 110 ? l.substring(0, 110) + "…" : l) + "[]";
                }
            }
            return "[lightgray](No error lines in log)[]";
        }catch(Throwable t){
            return "[lightgray](Failed to read log)[]";
        }
    }

    //region updates

    private static void checkUpdates(){
        ui.loadfrag.show("@loading");
        Http.get("https://api.github.com/repos/altRoot304/mindustry-ios/releases/tags/latest-ipa", res -> {
            ui.loadfrag.hide();
            try{
                String json = res.getResultAsString();
                java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("\"updated_at\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
                String updated = m.find() ? m.group(1).replace('T', ' ').replace('Z', ' ').substring(0, 16) : "?";
                java.util.regex.Matcher mn = java.util.regex.Pattern
                    .compile("\"name\"\\s*:\\s*\"(Mindustry-iOS[^\"]*)\"").matcher(json);
                String asset = mn.find() ? mn.group(1) : "(ipa)";
                ui.showInfo("[accent]Latest Build:[] " + asset + "\nPublished (UTC): " + updated +
                    "\nLocal Version: " + Version.buildString() +
                    "\n\nIf a newer version is available, update from your LiveContainer source or download the new IPA from Releases.");
            }catch(Throwable t){
                ui.showException(t);
            }
        }, err -> {
            ui.loadfrag.hide();
            ui.showException(err);
        });
    }

    //endregion

    //region logs

    private static void showLogs(){
        Fi logFile = dataDirectory.child("last_log.txt");
        String text;
        if(logFile.exists()){
            try{
                byte[] all = logFile.readBytes();
                int from = Math.max(0, all.length - 32 * 1024);
                text = new String(all, from, all.length - from, java.nio.charset.StandardCharsets.UTF_8);
                if(from > 0) text = "[gray](Showing last 32KB; share for full log)\n\n[/gray]" + text;
            }catch(Throwable t){
                text = "Read failed: " + t;
            }
        }else{
            text = "Log file does not exist (not generated yet on first launch).";
        }

        final String displayText = text;
        BaseDialog dialog = new BaseDialog("Run Log");
        dialog.cont.pane(p -> p.add(displayText).wrap().left().growX()).grow();
        dialog.buttons.defaults().height(56f).pad(4f);
        if(logFile.exists()){
            dialog.buttons.button(b -> {
                b.image(Icon.upload);
                b.add(" Share Full Log");
            }, () -> share(logFile));
        }
        dialog.buttons.button("@close", dialog::hide);
        dialog.show();
    }

    //endregion

    /** Reads the mod's own name from mod.json / mod.hjson inside the container. */
    private static String modMetaName(Fi f){
        try{
            for(String cand : new String[]{"mod.json", "mod.hjson"}){
                try{
                    Fi meta = f.child(cand);
                    if(meta.exists()){
                        String s = meta.readString();
                        java.util.regex.Matcher m = java.util.regex.Pattern
                            .compile("(?im)^\\s*\"?name\"?\\s*[:=]\\s*\"?([A-Za-z0-9_\\-.]+)").matcher(s);
                        if(m.find()) return m.group(1);
                    }
                }catch(Throwable ignored){
                }
            }
        }catch(Throwable ignored){
        }
        return f.nameWithoutExtension();
    }

    //region file utils

    private static void importTo(Fi dir, String... extensions){
        FileChooserParams params = FileChooser.open(extensions);
        params.title = "Import";
        params.submitMulti(files -> {
            try{
                for(Fi src : files){
                    Fi target = dir.child(src.name());
                    src.copyTo(target);
                }
                ui.showInfo("Imported " + files.length + " file(s).");
                page = pageOf(dir);
                rebuild();
            }catch(Throwable t){
                ui.showException(t);
            }
        });
    }

    private static int pageOf(Fi dir){
        if(dir.equals(modDirectory)) return 1;
        if(dir.equals(customMapDirectory)) return 2;
        if(dir.equals(schematicDirectory)) return 3;
        return 0;
    }

    private static void share(Fi f){
        try{
            platform.shareFile(f);
        }catch(Throwable t){
            ui.showException(t);
        }
    }

    private static Fi dirOf(Fi f){
        String abs = f.absolutePath();
        if(abs.startsWith(modDirectory.absolutePath())) return modDirectory;
        if(abs.startsWith(customMapDirectory.absolutePath())) return customMapDirectory;
        return saveDirectory;
    }

    private static Fi[] listFiles(Fi dir, String... exts){
        if(!dir.exists()) return new Fi[0];
        Seq<Fi> out = new Seq<>();
        for(Fi f : dir.list()){
            if(!f.isDirectory()){
                for(String e : exts){
                    if(f.extEquals(e)){
                        out.add(f);
                        break;
                    }
                }
            }
        }
        out.sortComparing(f -> -f.lastModified());
        return out.toArray(Fi.class);
    }

    private static int countFiles(Fi dir, String... exts){
        return listFiles(dir, exts).length;
    }

    private static int countModFiles(){
        return countFiles(modDirectory, "zip", "jar");
    }

    /** {count, bytes} */
    private static long[] dirStat(Fi dir){
        long[] out = new long[2];
        if(dir.exists()) statRecursive(dir, out, 0);
        return out;
    }

    private static void statRecursive(Fi dir, long[] out, int depth){
        if(depth > 4) return;
        for(Fi f : dir.list()){
            if(f.isDirectory()){
                statRecursive(f, out, depth + 1);
            }else{
                out[0]++;
                out[1] += f.length();
            }
        }
    }

    private static void deleteContents(Fi dir){
        if(!dir.exists()) return;
        for(Fi f : dir.list()){
            f.deleteDirectory();
        }
    }

    //endregion

    //region text helpers

    private static Table section(String text){
        Table t = new Table();
        t.add(text).color(Pal.accent).fontScale(1.05f).left().padTop(8f).padBottom(6f);
        t.row();
        t.image().color(Pal.accent).height(3f).growX();
        return t;
    }

    private static Label gray(String text){
        return new Label(text, Styles.outlineLabel);
    }

    private static String sizeText(Fi f){
        return formatSize(f.length());
    }

    private static String formatSize(long bytes){
        if(bytes < 1024) return bytes + " B";
        if(bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024f);
        return String.format("%.1f MB", bytes / 1024f / 1024f);
    }

    private static String dateText(Fi f){
        return dateFormat.format(new Date(f.lastModified()));
    }

    private static String shortPath(Fi f){
        String p = f.absolutePath();
        int i = p.lastIndexOf("Mindustry/");
        return i >= 0 ? p.substring(i) : p;
    }

    //endregion
}
