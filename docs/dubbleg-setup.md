# DubbleG connection and sharing

The DubbleG admin creates a phone credential at `/admin/stats-devices`. On the **display
phone**, open **SETTINGS** from the setup page, choose **CONNECT TO DUBBLEG**, paste the credential and connect. The same
page changes or disconnects it. The browser remote can open that dialog too. Credentials are encrypted using Android
Keystore, excluded from backups, and never included in the APK, LAN panel or history exports.

Once connected, game setup shows **SHARE THIS GAME'S STATS ONLINE**. Check it to upload that game's names, scores
and turn timings once a winner is recorded. The checkbox starts unchecked for each new game.
Alternatively, in **STATS**, open a past game, and hold **SHARE GAME**.
Send or open its unlisted link from the same page. DubbleG may decline
short games or games without turn records; the page shows its explanation. Shared games do
not enter official editions, community totals, announcements or the live-game pipeline.

Uploads are saved before sending and retry with backoff while the app runs. Closing the app
pauses upload processing; reopening resumes it. Credential or payload errors require action
and do not retry forever. Disconnecting pauses queued work until the same phone credential
is reconnected. The admin can revoke a phone’s upload access independently of Rabbit.

Deleting local history cancels pending work, but does not revoke a page already shared (an
upload already in flight may complete). The DubbleG admin can revoke, rotate or delete a
shared page at `/admin/casual-games`. Uninstalling deletes local history and queued uploads.

There are no bundled service credentials. The public app uses the same optional integration
as local builds; no private fork is needed. Backend changes and the API contract are described
in [API contract](dubbleg-stats.md).
