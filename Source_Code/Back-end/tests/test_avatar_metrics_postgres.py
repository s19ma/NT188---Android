"""Isolated PostgreSQL regression for avatar ownership, metrics and retries."""
from io import BytesIO
from uuid import uuid4
import pytest
from PIL import Image
from fastapi.testclient import TestClient
from sqlalchemy import delete
from sqlalchemy import update
from datetime import datetime, timedelta, timezone
from app.api.deps import get_current_user
from app.db.database import SessionLocal, engine
from app.main import app
from app.models.user import User
from app.models.video import Video
from app.models.vocabulary import Vocabulary
from app.models.user_vocabulary import UserVocabulary


@pytest.fixture
def setup():
    u = engine.url
    if (u.host, u.port, u.database, u.username) != ('127.0.0.1', 5433, 'english_video_flashcard_test', 'test_user'):
        pytest.skip('Dedicated local test database required')
    uid, other, video, vocab = uuid4(), uuid4(), uuid4(), uuid4()
    with SessionLocal() as db:
        db.add_all([User(id=uid,email=f'{uid.hex}@example.com',password_hash='fixture'), User(id=other,email=f'{other.hex}@example.com',password_hash='fixture'), Video(id=video,title='test',blob_name='test',status='published'), Vocabulary(id=vocab,lemma='fixture'+vocab.hex,language_code='en',cefr_level='A1')])
        db.commit()
        db.add(UserVocabulary(user_id=uid,vocabulary_id=vocab)); db.commit()
    active = [uid]
    def current():
        with SessionLocal() as db:
            user=db.get(User,active[0]); db.expunge(user); return user
    app.dependency_overrides[get_current_user] = current
    try:
        with TestClient(app) as client:
            yield client, active, uid, other, video
    finally:
        app.dependency_overrides.pop(get_current_user, None)
        with SessionLocal() as db:
            db.execute(delete(User).where(User.id.in_([uid,other])))
            db.execute(delete(Video).where(Video.id==video))
            db.execute(delete(Vocabulary).where(Vocabulary.id==vocab)); db.commit()


def test_avatar_validation_and_account_isolation(setup):
    client, active, uid, other, _ = setup
    assert client.get('/api/v1/users/me/avatar').status_code == 404
    data=BytesIO(); Image.new('RGB',(20,20),(30,40,50)).save(data,'PNG')
    assert client.post('/api/v1/users/me/avatar',files={'file':('x.png',data.getvalue(),'image/png')}).status_code == 200
    result=client.get('/api/v1/users/me/avatar')
    assert result.status_code==200 and result.headers['content-type'].startswith('image/jpeg')
    active[0]=other
    assert client.get('/api/v1/users/me/avatar').status_code == 404
    assert client.post('/api/v1/users/me/avatar',files={'file':('x.png',b'bad','image/png')}).status_code == 422
    assert client.post('/api/v1/users/me/avatar',files={'file':('x.jpg',b'x'*(2*1024*1024+1),'image/jpeg')}).status_code == 413
    active[0]=uid
    assert client.get('/api/v1/users/me/avatar').content == result.content


def test_watch_idempotency_cefr_and_flashcard_due_consistency(setup):
    client, active, _, other, video = setup
    key=str(uuid4()); path=f'/api/v1/users/me/progress/{video}/watch-events'
    body={'event_id':key,'duration_ms':12000}
    assert client.post(path,json=body).status_code==200
    assert client.post(path,json=body).status_code==200
    assert client.post(path,json={**body,'duration_ms':13000}).status_code==409
    stats=client.get('/api/v1/users/me/statistics').json()
    overview=client.get('/api/v1/users/me/flashcards/overview').json()
    assert stats['watch_time_ms']==12000 and stats['cefr_counts']['A1']==1
    assert stats['review_accuracy'] is None and stats['due_flashcards']==overview['due']
    card=client.get('/api/v1/users/me/flashcards').json()[0]['id']
    review={'request_id':str(uuid4()),'rating':'again'}
    assert client.post(f'/api/v1/users/me/flashcards/{card}/review',json=review).status_code==200
    assert client.post(f'/api/v1/users/me/flashcards/{card}/review',json=review).status_code==200
    stats=client.get('/api/v1/users/me/statistics').json()
    assert stats['measured_reviews']==1 and stats['review_accuracy']==0
    with SessionLocal() as db:
        db.execute(update(UserVocabulary).where(UserVocabulary.id==card).values(next_review_at=datetime.now(timezone.utc)-timedelta(seconds=1))); db.commit()
    assert client.post(f'/api/v1/users/me/flashcards/{card}/review',json={'request_id':str(uuid4()),'rating':'good'}).status_code==200
    stats=client.get('/api/v1/users/me/statistics').json()
    assert stats['measured_reviews']==2 and stats['review_accuracy']==50.0
    active[0]=other
    assert client.get('/api/v1/users/me/statistics').json()['watch_time_ms']==0
