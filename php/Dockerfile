FROM php:8.3-apache

RUN apt-get update \
    && apt-get install -y --no-install-recommends libicu-dev libonig-dev \
    && docker-php-ext-install intl mbstring pdo_mysql \
    && a2enmod rewrite \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /var/www/html
COPY public/ /var/www/html/
COPY src/ /var/www/src/
COPY public/.htaccess /var/www/html/.htaccess

ENV SESSION_FILE=/var/lib/inward-outward/sessions.json
RUN mkdir -p /var/lib/inward-outward && chown -R www-data:www-data /var/lib/inward-outward

EXPOSE 80
