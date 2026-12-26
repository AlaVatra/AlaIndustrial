# Supported Minecraft versions

`main` develops Minecraft 26.4 and builds Fabric and NeoForge. `mc/26.3` develops Minecraft 26.3 and builds
Fabric, NeoForge and Forge. Both receive features and fixes. `mc/26.2` is frozen: its published files and tags
stay available, but it gets no new releases. Target pull requests at the branch matching the game API.
Cross-version changes are adapted with `git cherry-pick -x` and tested on the destination branch.
Do not merge the complete Minecraft API port back into the older game branch.

New release tags use `vX.Y.Z-mc26.4` and `vX.Y.Z-mc26.3`. Historical tags remain unchanged.
Each tag publishes one file per loader on CurseForge and one GitHub Release.
The mod version inside each JAR remains X.Y.Z. One game release cannot replace another game's file.

A beta NeoForge dependency produces a beta NeoForge file and a GitHub prerelease. Fabric files
retain their own release channel.
