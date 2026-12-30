<?php
declare(strict_types=1);

use InwardOutward\Api;
use InwardOutward\ApiError;

require dirname(__DIR__) . '/src/Api.php';

try {
    $api = new Api();
    $api->handle();
} catch (ApiError $error) {
    http_response_code($error->status);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode(['message' => $error->getMessage()], JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
} catch (Throwable $error) {
    error_log((string) $error);
    http_response_code(500);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode(['message' => 'अंतर्गत सर्व्हर त्रुटी.'], JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
}
