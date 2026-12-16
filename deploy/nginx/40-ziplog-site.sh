#!/bin/sh
# nginx 공식 이미지가 기동 전에 실행하는 /docker-entrypoint.d 스크립트 (SDD-005 D12)
# - 인증서가 있으면 site(80→443 리다이렉트 + 443 API), 없으면 bootstrap(80 ACME 검증만)
# - certbot 이 갱신한 인증서를 읽도록 6시간마다 reload
set -eu

: "${DOMAIN:?DOMAIN 환경 변수가 필요합니다}"

rm -f /etc/nginx/conf.d/default.conf
if [ -f "/etc/letsencrypt/live/${DOMAIN}/fullchain.pem" ]; then
    template=site
else
    template=bootstrap
    echo "40-ziplog-site: ${DOMAIN} 인증서 없음 → bootstrap(80, ACME 검증만). 발급 후 nginx 를 재시작하세요"
fi
envsubst '${DOMAIN}' < "/etc/nginx/ziplog/${template}.conf.template" > /etc/nginx/conf.d/ziplog.conf

(while sleep 6h; do nginx -s reload; done) &
