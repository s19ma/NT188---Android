"""Replace one draft's thumbnail, leaving the previous blob intact."""
import argparse
import uuid
from pathlib import Path
from app.db.database import SessionLocal
from app.models.video import Video
from app.services.azure_storage import azure_storage


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("video_id", type=uuid.UUID)
    parser.add_argument("image", type=Path)
    args = parser.parse_args()
    if args.image.suffix.lower() not in {".jpg", ".jpeg"} or not args.image.is_file():
        parser.error("An existing JPEG image is required")
    with SessionLocal() as db:
        video = db.get(Video, args.video_id)
        if not video or video.status != "draft":
            raise ValueError("Video must exist and be a draft")
        blob = f"thumbnails/{video.id}/{uuid.uuid4().hex}.jpg"
        with args.image.open("rb") as image:
            azure_storage.upload_stream(blob, image, "thumbnail", "image/jpeg")
        video.thumbnail_blob_name = blob
        db.commit()
        print(f"Updated draft thumbnail: {video.id}")


if __name__ == "__main__":
    main()
