# Cosmetics shop and fitting room

- The cosmetics shop and collection are opened from the MinePolis system portal.
- The window uses a compact centered layout with a scrollable catalog and a separate fitting-room viewport.
- The fitting room renders the local player model and accessory-specific animated preview elements.
- Dragging inside the preview rotates the player model; it does not rotate a placeholder item.
- The preview uses local rendering only and does not send extra network packets.
- Pet accessories use client-side vanilla mob renderers beside the owner. These render-only entities are never added to the world and do not run AI, collision, pathfinding, or server tasks.
- The in-world pet renderer keeps a bounded cache (64 models), clears it on disconnect/world change, and follows the owner in render space.
- The preview effects are lightweight procedural approximations. Bespoke meshes, custom pet geometry, and final animation rigs remain a separate art/rendering pass.
