from __future__ import annotations

from app.providers.base import StorageProvider


class AliyunOSSStorageProvider(StorageProvider):
    """Alibaba Cloud OSS adapter for presigned multipart upload & 6h ASR fetch URLs."""

    def __init__(
        self,
        *,
        endpoint: str,
        bucket_name: str,
        access_key_id: str,
        access_key_secret: str,
        default_expire_sec: int = 21600,
    ) -> None:
        self.endpoint = endpoint
        self.bucket_name = bucket_name
        self.access_key_id = access_key_id
        self.access_key_secret = access_key_secret
        self.default_expire_sec = default_expire_sec
        self._bucket = None

    def _get_bucket(self):
        if self._bucket is not None:
            return self._bucket
        if not (self.endpoint and self.bucket_name and self.access_key_id and self.access_key_secret):
            raise RuntimeError("Aliyun OSS credentials are not fully configured")
        import oss2

        auth = oss2.Auth(self.access_key_id, self.access_key_secret)
        self._bucket = oss2.Bucket(auth, self.endpoint, self.bucket_name)
        return self._bucket

    def create_presigned_put_url(self, object_key: str, content_type: str = "application/octet-stream") -> str:
        bucket = self._get_bucket()
        return bucket.sign_url(
            "PUT",
            object_key,
            self.default_expire_sec,
            headers={"Content-Type": content_type},
        )

    def create_presigned_get_url(self, object_key: str, expires_sec: int = 21600) -> str:
        bucket = self._get_bucket()
        return bucket.sign_url("GET", object_key, expires_sec)

    def delete_object(self, object_key: str) -> None:
        bucket = self._get_bucket()
        bucket.delete_object(object_key)
