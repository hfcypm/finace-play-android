#!/usr/bin/env bash
set -euo pipefail

# Keep sort/comm behavior deterministic across developer machines and CI locales.
export LC_ALL=C

# Compare the published JVM-visible public/protected API of the PR base and
# candidate. The check is removal-sensitive: additions are reported for review,
# while removals or signature changes fail the build.

BASE_REPOSITORY="${1:?Usage: verify-framework-api-compatibility.sh <base-maven-repo> <candidate-maven-repo>}"
CANDIDATE_REPOSITORY="${2:?Usage: verify-framework-api-compatibility.sh <base-maven-repo> <candidate-maven-repo>}"
VERSION="0.1.0-SNAPSHOT"
MODE="${3:-compare}"
BASELINE_DIR="${4:-}"

if [[ "$MODE" != "compare" && "$MODE" != "--write-baseline" && "$MODE" != "--check-baseline" ]]; then
  echo "Unsupported mode: $MODE"
  echo "Usage: $0 <base-maven-repo> <candidate-maven-repo> [--write-baseline|--check-baseline <directory>]"
  exit 2
fi
if [[ "$MODE" != "compare" && -z "$BASELINE_DIR" ]]; then
  echo "A baseline directory is required for $MODE"
  exit 2
fi
MODULES=(
  core-config
  core-kernel
  core-store
  core-runtime
  core-uikit
  core-network-core
  core-network-okhttp
  core-router-annotations
  core-router-compiler
  core-router-api
)
ANDROID_JAR="${ANDROID_HOME:-}/platforms/android-35/android.jar"
WORK_DIR="$(mktemp -d)"
trap 'rm -rf "$WORK_DIR"' EXIT

if [[ ! -f "$ANDROID_JAR" ]]; then
  echo "::error title=Android SDK missing::Expected android.jar at $ANDROID_JAR"
  exit 1
fi

find_artifact() {
  local repository="$1"
  local artifact="$2"
  local extension="$3"
  local matches
  matches="$(find "$repository" -type f \
    -path "*/$artifact/$VERSION/$artifact-*.$extension" \
    ! -name '*-sources.*' ! -name '*-javadoc.*' -print | sort)"
  if [[ -z "$matches" ]]; then
    echo "::error title=Missing published artifact::$artifact *.$extension was not found under $repository"
    return 1
  fi
  printf '%s\n' "$matches" | tail -n 1
}

stage_repository() {
  local repository="$1"
  local label="$2"
  local target="$WORK_DIR/$label"
  mkdir -p "$target"

  for artifact in "${MODULES[@]}"; do
    local extension="jar"
    case "$artifact" in
      core-runtime|core-uikit|core-router-api) extension="aar" ;;
    esac
    local published
    published="$(find_artifact "$repository" "$artifact" "$extension")"
    local staged="$target/$artifact.jar"
    if [[ "$extension" == "aar" ]]; then
      unzip -p "$published" classes.jar > "$staged"
    else
      cp "$published" "$staged"
    fi
    if [[ ! -s "$staged" ]]; then
      echo "::error title=Empty classes artifact::$artifact produced an empty classes.jar"
      return 1
    fi
  done
}

if [[ "$MODE" == "compare" ]]; then
  stage_repository "$BASE_REPOSITORY" base
fi
stage_repository "$CANDIDATE_REPOSITORY" candidate

# javap needs referenced supertypes and signature types available. Include all
# published Framework class jars, cached Maven dependencies and the Android API.
CLASSPATH_FILES=("$ANDROID_JAR")
while IFS= read -r dependency_jar; do
  CLASSPATH_FILES+=("$dependency_jar")
done < <(find "$HOME/.gradle/caches/modules-2/files-2.1" -type f -name '*.jar' -print 2>/dev/null | sort)
while IFS= read -r framework_jar; do
  CLASSPATH_FILES+=("$framework_jar")
done < <(find "$WORK_DIR" -type f -name '*.jar' -print | sort)
OLD_IFS="$IFS"
IFS=:
CLASSPATH="${CLASSPATH_FILES[*]}"
IFS="$OLD_IFS"

generate_api_dump() {
  local label="$1"
  local output_dir="$WORK_DIR/api-$label"
  mkdir -p "$output_dir"

  for artifact in "${MODULES[@]}"; do
    local jar="$WORK_DIR/$label/$artifact.jar"
    local raw="$output_dir/$artifact.raw"
    local dump="$output_dir/$artifact.api"
    : > "$raw"

    while IFS= read -r class_file; do
      [[ "$class_file" == META-INF/versions/* ]] && continue
      [[ "$class_file" == module-info.class ]] && continue
      local class_name="${class_file%.class}"
      class_name="${class_name//\//.}"

      local bytecode
      # Put the artifact under inspection first so javap cannot accidentally resolve
      # the same class from the base revision's JAR earlier on the classpath.
      if ! bytecode="$(javap -classpath "$jar:$CLASSPATH" -protected -s -constants "$class_name" 2>"$WORK_DIR/javap.err")"; then
        echo "::error title=API inspection failed::$artifact :: $class_name"
        cat "$WORK_DIR/javap.err"
        return 1
      fi

      local declaration
      declaration="$(printf '%s\n' "$bytecode" | sed '/^Compiled from /d' | grep -m 1 -E '^(public|protected) ' || true)"
      # Package-private implementation classes are intentionally not part of
      # the supported external API surface.
      if [[ "$declaration" == public* || "$declaration" == protected* ]]; then
        printf '%s\n' "$bytecode" \
          | sed '/^Compiled from /d; /^[[:space:]]*$/d; /^[[:space:]]*[{}]$/d; s/^[[:space:]]*//' \
          >> "$raw"
      fi
    done < <(jar tf "$jar" | grep '\.class$' | sort)

    sort -u "$raw" > "$dump"
    rm "$raw"
    if [[ ! -s "$dump" ]]; then
      echo "::error title=Empty API dump::$artifact has no public/protected class signatures"
      return 1
    fi
    echo "Generated $label API inventory: $artifact ($(wc -l < "$dump" | tr -d ' ') signature lines)"
  done
}

if [[ "$MODE" == "compare" ]]; then
  generate_api_dump base
fi
generate_api_dump candidate

if [[ "$MODE" == "--write-baseline" ]]; then
  mkdir -p "$BASELINE_DIR"
  for artifact in "${MODULES[@]}"; do
    cp "$WORK_DIR/api-candidate/$artifact.api" "$BASELINE_DIR/$artifact.api"
    echo "Wrote API baseline: $BASELINE_DIR/$artifact.api"
  done
  exit 0
fi

if [[ "$MODE" == "--check-baseline" ]]; then
  FAILED=0
  for artifact in "${MODULES[@]}"; do
    baseline="$BASELINE_DIR/$artifact.api"
    candidate="$WORK_DIR/api-candidate/$artifact.api"
    removed="$WORK_DIR/$artifact.baseline-removed"
    added="$WORK_DIR/$artifact.baseline-added"
    if [[ ! -s "$baseline" ]]; then
      FAILED=1
      echo "::error title=Missing API baseline::$baseline is missing or empty"
      continue
    fi
    comm -23 "$baseline" "$candidate" > "$removed"
    comm -13 "$baseline" "$candidate" > "$added"
    if [[ -s "$removed" ]]; then
      FAILED=1
      echo "::error title=Framework API baseline::$artifact removes or changes committed public/protected signatures:"
      sed 's/^/  - /' "$removed"
    else
      echo "Baseline compatible: $artifact"
    fi
    if [[ -s "$added" ]]; then
      echo "::notice title=Framework API additions::$artifact adds public/protected signatures; review and update the baseline intentionally."
      sed 's/^/  + /' "$added"
    fi
  done
  if [[ "$FAILED" -ne 0 ]]; then
    echo "::error title=Framework API baseline failed::Restore removed signatures or intentionally version the breaking change and update the baseline with review."
    exit 1
  fi
  echo "Committed Framework public/protected API baseline check passed."
  exit 0
fi

FAILED=0
for artifact in "${MODULES[@]}"; do
  old_dump="$WORK_DIR/api-base/$artifact.api"
  new_dump="$WORK_DIR/api-candidate/$artifact.api"
  removed="$WORK_DIR/$artifact.removed"
  added="$WORK_DIR/$artifact.added"
  comm -23 "$old_dump" "$new_dump" > "$removed"
  comm -13 "$old_dump" "$new_dump" > "$added"

  if [[ -s "$removed" ]]; then
    FAILED=1
    echo "::error title=Framework API compatibility::$artifact removes or changes existing public/protected signatures:"
    sed 's/^/  - /' "$removed"
  else
    echo "Compatible existing API: $artifact"
  fi

  if [[ -s "$added" ]]; then
    echo "::notice title=Framework API additions::$artifact adds public/protected signatures; review the additions before approval."
    sed 's/^/  + /' "$added"
  fi
done

if [[ "$FAILED" -ne 0 ]]; then
  echo "::error title=Framework API compatibility failed::Do not remove or change published public/protected signatures in the current compatibility line. Deprecate first or plan a major-version migration."
  exit 1
fi

echo "Framework public/protected JVM API compatibility check passed."
