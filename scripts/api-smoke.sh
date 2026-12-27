#!/usr/bin/env bash
# 全页面 API 冒烟测试（本地运行）：
# 读取仓库根的 finance.local.properties（gitignored）或环境变量 FINANCE_API_KEY / FINANCE_API_BASE_URL，
# 用 x-api-key 头逐页请求代表性接口，检查信封 code：0=通过，2004=受限接口（密钥未开通，属预期），
# 2001/2003/401=鉴权失败，网络/HTTP 异常=失败。退出码：存在鉴权/网络失败时为 1。
set -u

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
PROPS="$ROOT/finance.local.properties"

prop() { grep -E "^$1=" "$PROPS" 2>/dev/null | head -n 1 | cut -d= -f2-; }

API_KEY="${FINANCE_API_KEY:-$(prop finance.api.key)}"
BASE_URL="${FINANCE_API_BASE_URL:-$(prop finance.base.url)}"
BASE_URL="${BASE_URL%/}"

if [ -z "${API_KEY:-}" ] || [ -z "${BASE_URL:-}" ]; then
  echo "缺少配置：请复制 finance.local.properties.example 为 finance.local.properties 并填写" >&2
  echo "finance.api.key / finance.base.url，或设置环境变量 FINANCE_API_KEY / FINANCE_API_BASE_URL。" >&2
  exit 2
fi

# 「页面|路径?查询」——路径与查询与 App 内仓库层调用一致（示例值取自 EndpointCatalog）
CASES=(
  "工作台/行情|/api/a-share-index/prices/snapshot?thscodes=000001.SH,399001.SZ,886042.TI,881101.TI"
  "行情中心|/api/a-share/prices/snapshot?thscodes=600519.SH,000001.SZ"
  "行情中心|/api/meta/tickers/list?asset_type=a-share&limit=3&offset=0"
  "个股K线|/api/a-share/prices/historical?thscode=600519.SH&interval=1d&start=1716105600000&end=1747641600000&adjust=forward"
  "个股估值|/api/a-share/valuations/snapshot?thscodes=600519.SH,000001.SZ"
  "个股受限抽样|/api/a-share/capital-flow/snapshot?thscode=600519.SH"
  "指数目录|/api/a-share-index/catalog/ths-index-list?tag=cn_concept"
  "基金资料|/api/fund/profile/detail?thscode=025480.OF"
  "基金净值|/api/fund/performance/nav?thscode=510300.SH&range=year&nav_type=unit"
  "基金募集|/api/fund/offerings/list?subscribe=active"
  "期货品种|/api/futures/varieties/list"
  "期货合约|/api/futures/contracts/list?limit=3&offset=0"
  "期权合约|/api/options/contracts/list?limit=3&offset=0"
  "特色涨停统计|/api/a-share/special-data/limit-up-statistics?date=2026-12-25"
  "特色涨停池|/api/a-share/special-data/limit-up-pool?page=1&size=3&sort_field=limit_up_time&sort_dir=desc"
  "特色龙虎榜|/api/a-share/special-data/dragon-tiger-list?board_type=org&date=2026-12-25"
  "特色飙升榜|/api/a-share/special-data/skyrocket-list?period=hour"
  "特色热股榜|/api/a-share/special-data/hot-stock-list?period=day"
  "特色异动|/api/a-share/special-data/anomaly-analysis-list"
  "资讯快讯|/api/news/flash/list?tag_id=21103&seq=0"
  "资讯公告|/api/news/notice/list?thscode=600519.SH&ctime=0&limit=3&classify=all"
  "A股新股|/api/a-share/ipo/calendar-list?market=sh_sz&status=upcoming"
  "港股新股|/api/hk-share/ipo/calendar-list?status=subscribable"
  "交易日历|/api/a-share/calendar/trading-days?start_date=20261201&end_date=20261227"
  "全局搜索|/api/meta/tickers/search?q=%E5%B9%B3%E5%AE%89&limit=3"
  "数据导出|/api/dump/market-dumps/daily-k-10d/download-url"
)

extract_code() {
  if command -v python3 >/dev/null 2>&1; then
    python3 -c 'import sys,json
try:
    print(json.load(sys.stdin).get("code",""))
except Exception:
    print("")' 2>/dev/null
  else
    grep -o '"code":[0-9]*' | head -n 1 | cut -d: -f2
  fi
}

extract_msg() {
  if command -v python3 >/dev/null 2>&1; then
    python3 -c 'import sys,json
try:
    print(json.load(sys.stdin).get("message","") or "")
except Exception:
    print("")' 2>/dev/null
  else
    grep -o '"message":"[^"]*"' | head -n 1 | cut -d'"' -f4
  fi
}

pass=0; restricted=0; warn=0; fail=0
printf '%-14s %-8s %-8s %s\n' "页面" "HTTP" "code" "备注"
for entry in "${CASES[@]}"; do
  name="${entry%%|*}"; rel="${entry#*|}"
  body="$(mktemp)"
  http="$(curl -sS -m 60 -o "$body" -w '%{http_code}' -H "x-api-key: $API_KEY" "$BASE_URL$rel" 2>/dev/null)"
  bytes="$(wc -c < "$body" | tr -d ' ')"
  code="$(extract_code < "$body")"
  msg="$(extract_msg < "$body")"
  case "$code" in
    0) verdict="PASS"; pass=$((pass+1)) ;;
    2004) verdict="受限(预期)"; restricted=$((restricted+1)) ;;
    2001|2003|401|403) verdict="鉴权失败"; fail=$((fail+1)) ;;
    *) 
      if [ "$http" = "000" ]; then verdict="网络失败"; fail=$((fail+1));
      else verdict="WARN"; warn=$((warn+1)); fi ;;
  esac
  printf '%-14s %-8s %-8s %s %s\n' "$name" "$http" "${code:-空}" "$verdict" "(${bytes}B ${msg})"
  rm -f "$body"
done

echo
echo "通过 $pass · 受限 $restricted · 警告 $warn · 失败 $fail"
echo "目标地址：$BASE_URL（受限接口为密钥权限问题，非代码缺陷；13 个受限接口抽样 1 个）"
[ "$fail" -eq 0 ] && exit 0 || exit 1
