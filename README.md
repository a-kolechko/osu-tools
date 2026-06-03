# osu-tools (Java / Spring Boot)

A multi-tool osu! web app — a Spring Boot server that hosts several osu! analysis tools
behind one UI. Open <http://localhost:8080> for the tool launcher.

Tools:

- **Ranked-Avg-Rank** — average rank & ranked-play rating of your opponents in ranked play.
- **Popular Maps** — find the most popular beatmaps among players in a rank range, then
  analyze, filter and download them. A multi-step pipeline: fetch-players → fetch-scores →
  (analyze / missing / enrich) → filter → download, plus a standalone analyze-local and a
  user-map-scores lookup. The analyze/missing/enrich commands read your local osu! files
  (osu!.db / Songs / scores.db) directly.

## Prerequisites

- JDK 21+ and Maven (this project ships only a `pom.xml`). On Windows:
  ```powershell
  winget install EclipseAdoptium.Temurin.21.JDK
  ```
  Maven isn't in winget; use a portable copy (see the build command below).
- An osu! OAuth app (register at <https://osu.ppy.sh/home/account/edit>).

## Configuration

```powershell
$env:OSU_CLIENT_ID = "your_client_id"
$env:OSU_CLIENT_SECRET = "your_client_secret"
# optional: where pipeline artifacts are stored (default ./workspace)
$env:OSU_WORKSPACE_DIR = "D:\osu-workspace"
```

## Run

```powershell
mvn spring-boot:run
```

Then open <http://localhost:8080>.

## Pipeline chaining (Popular Maps)

Popular-maps commands feed each other by file. Instead of re-uploading intermediary files,
every command writes its output into a **server-side artifact workspace** (`./workspace/`),
and each command's *input* is selected from existing artifacts by id in the UI. Long-running
commands run as background **jobs** with live progress.

## REST API (selected)

```
# ranked-avg-rank
GET  /api/ranked-avg-rank?userId={id}&period={DAY|WEEK|MONTH|ALL}

# popular-maps
POST /api/popular-maps/fetch-players      {minRank,maxRank,countries?}      -> {jobId}
POST /api/popular-maps/fetch-scores       {playersArtifactId}               -> {jobId}
POST /api/popular-maps/filter             {inputArtifactId,mods,sort,...}   -> {filteredArtifactId,...}
POST /api/popular-maps/user-map-scores    {beatmapId,userId,mode?}          -> {artifactId,scores}
POST /api/popular-maps/download           {inputArtifactId}                 -> {jobId}
POST /api/popular-maps/analyze            {inputArtifactId,dbPath,songsPath} -> {jobId}
POST /api/popular-maps/analyze-local      {dbPath,songsPath,starMin?,starMax?} -> {jobId}
POST /api/popular-maps/missing            {inputArtifactId,dbPath}          -> {jobId}
POST /api/popular-maps/enrich             {inputArtifactId,dbPath,osuScoresPath?,mcosuScoresPath?} -> {jobId}
POST /api/popular-maps/pp-index           {dbPath,songsPath,starMin?,starMax?,mods?} -> {jobId}
GET  /api/popular-maps/config             # default local osu! paths (UI prefill)
GET  /api/popular-maps/jobs/{id}
GET  /api/popular-maps/artifacts[?type=PLAYERS,POPULARITY,...]
GET  /api/popular-maps/artifacts/{id}/download
GET  /api/popular-maps/artifacts/{id}/zip      # for DOWNLOAD_DIR artifacts
DELETE /api/popular-maps/artifacts/{id}
```

## Test

```powershell
mvn test
```

## Project layout

```
com.osudev.osutools
  OsuToolsApplication
  common/      OsuProperties, OsuTokenProvider (shared OAuth), RateLimiter, OsuApiSupport
  workspace/   Artifact, ArtifactType, WorkspaceService (artifact store + index.json)
  jobs/        Job, JobService, ProgressReporter (background jobs)
  web/         ApiExceptionHandler (shared)
  rankedavgrank/  client, model, service, web   (the ranked-avg-rank tool)
  popularmaps/    api (osu! DTOs), model, local (osu!.db/scores.db/.osu parsers + analysis),
                  diff (osu! difficulty + pp), service (9 commands), web (controller)
resources/static/  index.html (launcher), ranked-avg-rank.html, popular-maps.html
```

## Status

All 9 popular-maps commands are implemented: fetch-players, fetch-scores, filter,
user-map-scores, download (online); analyze, analyze-local, missing, enrich (local osu! files);
and pp-index.

### pp-index accuracy caveat

`pp-index` computes osu!'s difficulty + pp in `popularmaps.diff` (slider geometry, stacking,
aim/speed/flashlight strain skills, star + pp). This calculation is **approximate**, not an
exact match for osu!'s official values: on a 6.0–6.1★ NM sample, median star error ~11%
(slightly low), median 99%-FC pp error ~19%, catastrophic outliers ~0.5%. `pp_index` is a
*relative* metric (pp vs a fitted baseline), so a consistent bias largely cancels, but per-map
fidelity is modest (index correlation ~0.5). The main known gap is the **rhythm evaluator**
(currently neutral), which suppresses speed on rhythmically complex maps. Treat pp-index as a
rough relative signal.
