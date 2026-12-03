# NimblePods Play subscription setup

The Play flavor reads subscription product details from Google Play Billing. Before testing purchases in Play:

1. Create the subscription product ID `nimblepods_premium_monthly` in Play Console.
2. Add an auto-renewing monthly base plan priced at ₹499 per month.
3. Add a 1-month free-trial offer to that base plan and activate the product and offer. The app selects an eligible one-month free-trial offer when Play returns one; otherwise it uses an eligible regular offer.
4. Add license testers and test with an internal testing track. Use a Play-installed build signed with the configured upload key; sideloaded debug APK purchase flow is not a valid Play Billing test.

The app displays the localized price and trial terms returned by Google Play rather than hard-coding the ₹499 price. The package includes source only: its former APK and AAB were from a build made before subscription billing was added, so they have been removed to prevent testing the wrong binaries. Build a fresh bundle from `android/` with `./gradlew :app:bundlePlayRelease` after the Play product is active and CI signing secrets are configured.

The client can recognize current purchases, pending purchases, and Play-reported suspended purchases. It does not claim to distinguish every grace-period or account-hold state. Reliable, authoritative subscription lifecycle verification requires server-side checks with the Google Play Developer API and subscription notifications.
