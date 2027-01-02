## Some Information (.jar)

put your java mods ALSO HERE, not only on bundled-mods, but also here, OR THEY WILL NOT WORK AND CRASH.

btw delete any mods that you dont want, cuz they are my 😡.

# Java Mod Bundling Directory

Place the Java mod `.jar` files you want bundled into the IPA in this directory (commit them to the repository, then trigger a build).

- During the build, these `.jar` files will be AOT-compiled into the executable, and `force-link` rules will be registered automatically;
- After installing, you still need to import the same `.jar` file inside the game—the game will recognize its metadata and use the built-in classes directly;
- If a `.jar` was not included in the current build, the game will report a load failure without affecting other mods.
