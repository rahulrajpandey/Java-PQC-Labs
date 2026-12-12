#!/usr/bin/env bash
set -euo pipefail

script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
repo_root=$(cd -- "$script_dir/../.." && pwd)
tools_dir="$repo_root/.tools/ch09"
kubeconfig="$tools_dir/kubeconfig"
kind_version=v0.33.0
kubectl_version=v1.37.4
cluster_name=settlesafe
context="kind-$cluster_name"

mkdir -p "$tools_dir"

case "$(uname -s)" in
  Darwin) platform=darwin ;;
  Linux) platform=linux ;;
  *)
    echo "Chapter 9 helper supports macOS and Linux (including WSL2)." >&2
    exit 2
    ;;
esac

case "$(uname -m)" in
  x86_64 | amd64) architecture=amd64 ;;
  arm64 | aarch64) architecture=arm64 ;;
  *)
    echo "Unsupported CPU architecture: $(uname -m)" >&2
    exit 2
    ;;
esac

sha256_file() {
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$1" | awk '{print $1}'
  elif command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$1" | awk '{print $1}'
  else
    echo "Install sha256sum or shasum to verify downloaded Kubernetes tools." >&2
    exit 2
  fi
}

ensure_binary() {
  local path=$1
  local binary_url=$2
  local checksum_url=$3
  local checksum_file="$tools_dir/.checksum"
  local expected_checksum

  curl --fail --location --silent --show-error --output "$checksum_file" "$checksum_url"
  expected_checksum=$(awk 'NR == 1 {print $1}' "$checksum_file")
  if [[ -z "$expected_checksum" ]]; then
    echo "Could not read the published checksum for $(basename "$path")." >&2
    exit 1
  fi

  if [[ ! -x "$path" ]] || [[ "$(sha256_file "$path")" != "$expected_checksum" ]]; then
    curl --fail --location --silent --show-error --output "$path" "$binary_url"
    chmod 0555 "$path"
    if [[ "$(sha256_file "$path")" != "$expected_checksum" ]]; then
      rm -f "$path"
      echo "Checksum verification failed for $(basename "$path")." >&2
      exit 1
    fi
  fi
}

kind_binary_name="kind-$platform-$architecture"
kind_binary="$tools_dir/$kind_binary_name"
kind_release_url="https://github.com/kubernetes-sigs/kind/releases/download/$kind_version"
ensure_binary \
  "$kind_binary" \
  "$kind_release_url/$kind_binary_name" \
  "$kind_release_url/$kind_binary_name.sha256sum"

kubectl_binary="$tools_dir/kubectl"
kubectl_release_url="https://dl.k8s.io/release/$kubectl_version/bin/$platform/$architecture/kubectl"
ensure_binary "$kubectl_binary" "$kubectl_release_url" "$kubectl_release_url.sha256"

case "${1:-}" in
  up)
    docker build --target ch09 --tag settlesafe:ch09 "$repo_root"
    if ! "$kind_binary" get clusters | grep -Fxq "$cluster_name"; then
      KUBECONFIG="$kubeconfig" "$kind_binary" create cluster \
        --name "$cluster_name" \
        --config "$script_dir/kind.yaml" \
        --wait 90s
    fi
    "$kind_binary" load docker-image settlesafe:ch09 --name "$cluster_name"
    "$kubectl_binary" --kubeconfig "$kubeconfig" --context "$context" apply \
      --filename "$script_dir/settlesafe.yaml"
    "$kubectl_binary" --kubeconfig "$kubeconfig" --context "$context" \
      --namespace settlesafe rollout status deployment/settlesafe --timeout=120s
    "$kubectl_binary" --kubeconfig "$kubeconfig" --context "$context" \
      --namespace settlesafe get deployment,pods,service
    echo "Run '$0 port-forward' in another terminal, then request http://127.0.0.1:18080/api/v1/status."
    ;;
  status)
    "$kubectl_binary" --kubeconfig "$kubeconfig" --context "$context" \
      --namespace settlesafe get deployment,pods,service
    ;;
  logs)
    "$kubectl_binary" --kubeconfig "$kubeconfig" --context "$context" \
      --namespace settlesafe logs --selector app.kubernetes.io/name=settlesafe --all-containers=true --prefix=true
    ;;
  port-forward)
    echo "The port-forward stays open. Leave this terminal running and use another terminal for:"
    echo "curl --fail http://127.0.0.1:18080/api/v1/status"
    "$kubectl_binary" --kubeconfig "$kubeconfig" --context "$context" \
      --namespace settlesafe port-forward --address 127.0.0.1 service/settlesafe 18080:8080
    ;;
  down)
    KUBECONFIG="$kubeconfig" "$kind_binary" delete cluster --name "$cluster_name"
    ;;
  *)
    echo "Usage: $0 {up|status|logs|port-forward|down}" >&2
    exit 2
    ;;
esac
