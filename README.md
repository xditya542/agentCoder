# FoodBridge — Real-Time Surplus Food Redistribution Platform

Final-year **B.Tech CSE** project. Donors (weddings, restaurants, hostels,
colleges) list surplus food; verified NGOs / shelters nearby claim it;
handover is verified with a one-time OTP; the impact dashboard records
every rescued meal.

> This is the **standalone, college-submittable** build: Python Flask +
> SQLite, plain HTML/CSS/JS, no build step, no npm, no paid services.

## The 3 working modules

### 1. Donor Module
Create a listing: food type, quantity, veg / non-veg, prep time, pickup
deadline, location. Every listing shows a **live countdown** to its pickup
deadline and a status that moves through
**Available → Claimed → Collected**, or **Expired** if the deadline passes
(expired automatically on the next board refresh).

### 2. NGO / Receiver Module
Browse nearby listings and see every NGO **ranked by Match Score** with
the score breakdown shown. NGOs can register, and an NGO can **Claim**
a listing — claiming generates a **4-digit OTP** and locks the listing
so nobody else can claim it.

### 3. Handover + Impact Dashboard
Enter the OTP to verify handover. A **wrong OTP is rejected** with an
error; the **correct OTP** marks the listing **Collected** and logs the
meals rescued. The dashboard shows total meals rescued, successful
pickups, average pickup time, active / expired listings, and the list of
completed pickups with an OTP-verified ✓ mark. A **Demo Reset** button
restores the seed data so the demo can be re-run fresh.

## How the Match Score works

From the proposal (p. 11):

```
Match Score = Distance (40) + Quantity Compatibility (25)
            + Time Urgency (20) + Category Fit (10)
            + Verification Status (5)  =  100 max
```

- **Distance / 40** — ≤ 2 km: 40 · ≤ 5 km: 30 · ≤ 10 km: 20 · ≤ 15 km: 10 · else 5
- **Quantity / 25** — capacity ≥ quantity: 25 · ≥ half: 18 · ≥ quarter: 10 · else 5
- **Urgency / 20** — ≤ 30 min left: 20 · ≤ 60 min: 15 · ≤ 120 min: 10 · else 5
- **Category / 10** — NGO accepts this food type (veg / non-veg / both): 10, else 5
- **Verification / 5** — verified organisation: 5, unverified: 0

Logic lives in `matching.py` (`compute_match_score`, `rank_organizations`)
so it can be quoted / defended in the viva.

### Worked example — the Andheri wedding (proposal p. 3, 11)

200 meals, Veg Biryani / Dal / Roti, 60 minutes left:

| NGO | Distance | Capacity | Verified | Score | Outcome |
| --- | --- | --- | --- | --- | --- |
| Hope Foundation | 2 km | 150 | Yes | **88** (40+18+15+10+5) | **Recommended first** |
| Seva Trust | 7 km | 300 | Yes | 75 (20+25+15+10+5) | Lower priority |
| Annada Shelter | 4.5 km | 80 | Yes | 70 (30+10+15+10+5) | Lower priority |
| Care Kitchen | 3 km | 200 | No | 80 (30+25+15+10+0) | Second — loses 5 pts, unverified |

Hope Foundation ranks first despite a smaller capacity, because it is
closest and verified; Care Kitchen is close and big enough, but loses
its 5 verification points. (Exact totals depend on the minutes remaining
at the moment of the demo — the breakdown is shown on screen, so explain
it from the breakdown, not from memory.)

## How to run

```bash
python -m venv venv
# Windows:  venv\Scripts\activate
# Mac/Linux: source venv/bin/activate
pip install -r requirements.txt
python app.py
```

Open **http://127.0.0.1:5000** in a browser.

The SQLite file `foodbridge.db` is created on first run and seeded
automatically — **do not ship a stale .db**; delete it and re-run to
re-seed. A `Demo Reset` button (and `POST /api/reset`) restores the
seed data at any time.

## 5-minute viva demo flow

| Min | What to do | What to say |
| --- | --- | --- |
| 0:00–0:30 | Open the app; point at the dashboard | "Seed data: 85 meals rescued, 2 pickups already done." |
| 0:30–1:30 | **Module 1** — Donor form: create a listing, e.g. "Dal Khichdi, 100 meals, veg, 60 min" | "Listing created, live countdown is running, status Available." |
| 1:30–2:30 | **Module 2** — select that listing, show the ranked NGOs and the score breakdown | "Match Score is Distance 40 + Quantity 25 + Urgency 20 + Category 10 + Verification 5. Hope Foundation ranks first." |
| 2:30–3:30 | Click **Claim** on the top NGO | "Claiming locks the listing and generates a 4-digit OTP." |
| 3:30–4:15 | **Module 3** — enter a **wrong OTP** first | "Wrong OTP is rejected — handover cannot be faked." |
| 4:15–5:00 | Enter the **correct OTP**, then show the dashboard | "Listing is Collected; meals rescued and pickups have increased." |

## Project structure

```
app.py                 Flask app, SQLite storage, all API routes
matching.py            Match Score logic (separate module for the viva)
templates/index.html   Frontend page (3 modules + dashboard)
static/style.css       Styling
static/app.js          Frontend logic (fetch API, countdown, OTP flow)
requirements.txt       Flask only
README.md              This file
foodbridge.db          Created on first run (not shipped)
```

API (all JSON): `GET /api/board` · `GET /api/matches/<listing_id>` ·
`POST /api/listings` · `POST /api/organizations` · `POST /api/claims` ·
`POST /api/verify` · `POST /api/reset`

## Honest note — what this build is / is not

- ✅ Working: all 3 modules above, Match Score, OTP handover, dashboard,
  Demo Reset, local SQLite persistence.
- ⚠️ **Demo simplifications (say these in the viva, don't hide them):**
  this standalone ZIP uses **local SQLite + the demo OTP shown on screen**
  (not SMS), no **Firebase Auth**, no **live Google Maps**, no **FCM
  push notifications**. Those are in the proposal as architecture /
  future scope (proposal pp. 9, 13, 15), and would be the next steps with
  real organisations — the matching, claiming and verification logic
  here is the same either way.
