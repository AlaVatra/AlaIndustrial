# Changelog

## 0.1.247

<p><img alt="Ala Industrial Minecraft mod: blueprint board with photos of a garden drone over a potato farm, an energy sink, a monitor wall and a quarry" src="https://raw.githubusercontent.com/AlaVatra/AlaIndustrial/v0.1.247-mc26.4/release-media/v0.1.247-mc26.4/changelog.png" width="720"></p>

This update adds the Creative Energy Sink and fixes item copying in the Monitor Panel, lost Garden Drone harvests and several blueprint problems.

### New

- **Creative Energy Sink.** A creative-only block that takes in EU from any side and never fills up. Set a limit
  and see the current, average and total intake in its window.

### Bug Fixes

- **Monitor Panel no longer copies items.** The panel keeps only a sample: the item stays in your hand, and clearing or breaking the panel gives nothing back.
- **Mob beacon and elevator blueprints.** The beacon's cable is drawn from below, the side that takes power. The winch text now says the lamp shows a shaft without gaps.
- **Elevator items.** Water no longer disappears behind the glass of a held, framed or dropped elevator station or shaft.
- **First steps in the Guide Book.** The book now starts with machines that need no Electronic Circuit, then explains where to get the circuit and emeralds.
- **Blueprint corner.** Long text in the corner of a blueprint sheet no longer runs out of its frame.
- **Garden Drone brings the whole harvest.** With an empty output, potatoes, carrots and onions gave only their first stack and the rest was lost.
- **Quarry screen shows the right energy.** Charge and capacity above 32,767 EU turned negative in some builds of the mod. Every machine screen now reads them right, also with a bigger buffer set in the config.
- **Crash at startup.** The mod starts again on current loader builds for Minecraft 26.4 and 26.4.1. Update your
  loader if the game asks for it.
