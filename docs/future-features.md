# Future features

Ideas agreed for later. None of these are built.

## Outfit from a mirror photo
Take or upload a photo of what you're wearing. The app finds the garments, matches them to the
wardrobe, shows its guesses to confirm or change, then saves the outfit. All on the phone.

- Difficulty: moderate. Matching worn clothes to wardrobe photos is the hard part.
- First step: test models on about five mirror photos against a real wardrobe (from a backup) and
  see how often the right item is in the top three. Check model licences and app size.

## Accessories
Better support for watches, scarves, sunglasses and so on. An `Accessories` category already
exists, so this means types within it, and checking that background removal copes with small items.

## Sub-categories and filtering
Choosing a category shows its types to filter by, for Tops, Bottoms and Shoes, for example
T-shirts, long sleeves, jackets and hoodies under Tops.

- Decide whether jackets stay under `Outerwear` (today's separate category) or move under Tops.
- Existing items need a database migration, and backups must keep reading older files.

## Your own categories
Create categories and sub-categories, and rename, reorder or remove the built-in ones. Do this together
with "Sub-categories and filtering" above, because both replace today's fixed list.

- Categories are fixed in the code today, so they need a table of their own in the database, with a migration.
- Decide what happens to the clothes in a category that is removed: ask where to move them.
- Backups must carry the categories, and still read older files.

## Wear log
Tap "Wore this today" on an item or outfit, to see what is worn most and what never is.

## Outfit ideas
A shuffle button that combines a top, bottoms and shoes for the season. Better once there is a wear log.

## Better automatic cutouts
A stronger background-removal model, for a bigger app. Worth it only if cutouts often need fixing by hand.
