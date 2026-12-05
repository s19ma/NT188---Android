"""Verify dictionary CRUD on a disposable Neon branch, then roll back."""
import uuid
from sqlalchemy import create_engine, select
from sqlalchemy.orm import Session
from app.core.config import settings
settings.database_url = settings.database_url.replace('ep-icy-lab-a16xdltv', 'ep-spring-water-a1vcrpon')
settings.direct_database_url = settings.direct_database_url.replace('ep-icy-lab-a16xdltv', 'ep-spring-water-a1vcrpon')
from app.api.v1.endpoints.admin import VocabularyCreate, VocabularyEdit, admin_create_dictionary, admin_edit_dictionary, admin_delete_dictionary
from app.models.vocabulary import Vocabulary

engine = create_engine(settings.direct_database_url)
with engine.connect() as conn:
    outer = conn.begin()
    try:
        with Session(bind=conn, join_transaction_mode='create_savepoint') as db:
            word = 'testword' + uuid.uuid4().hex[:12]
            result = admin_create_dictionary(VocabularyCreate(lemma=word, vietnamese_definition='Nghĩa thử'), db=db, _=None)
            word_id = uuid.UUID(result['id'])
            admin_edit_dictionary(word_id, VocabularyEdit(vietnamese_definition='Đã sửa'), db=db, _=None)
            assert db.scalar(select(Vocabulary.vietnamese_definition).where(Vocabulary.id == word_id)) == 'Đã sửa'
            admin_delete_dictionary(word_id, db=db, _=None)
            assert db.scalar(select(Vocabulary.id).where(Vocabulary.id == word_id)) is None
            print('PASS dictionary create/read/update/delete')
    finally:
        outer.rollback()
engine.dispose()
