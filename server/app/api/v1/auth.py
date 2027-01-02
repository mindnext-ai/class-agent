from __future__ import annotations

from typing import Optional
from uuid import UUID

from fastapi import APIRouter, Depends, HTTPException, status
from fastapi.security import HTTPAuthorizationCredentials
from pydantic import BaseModel, Field
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.config import get_settings
from app.core.database import get_db
from app.core.security import (
    bearer_scheme,
    create_access_token,
    decode_access_token_claims,
    get_current_user,
    hash_password,
    verify_password,
)
from app.models.entities import User, UserAgentSettings
from app.services.session_store import get_session_store

router = APIRouter(prefix="/auth", tags=["auth"])


class AuthCredentials(BaseModel):
    username: str = Field(min_length=3, max_length=128)
    password: str = Field(min_length=6, max_length=128)
    display_name: str = Field(default="", max_length=128)


class RefreshRequest(BaseModel):
    refresh_token: str = Field(min_length=1, max_length=256)


class LogoutRequest(BaseModel):
    refresh_token: Optional[str] = Field(default=None, min_length=1, max_length=256)


class TokenResponse(BaseModel):
    access_token: str
    refresh_token: Optional[str] = None
    expires_in: int = Field(default_factory=lambda: get_settings().jwt_expire_minutes * 60)
    token_type: str = "bearer"
    user_id: str
    username: str
    display_name: str
    is_demo: bool


@router.post("/register", response_model=TokenResponse, status_code=status.HTTP_201_CREATED)
async def register(payload: AuthCredentials, db: AsyncSession = Depends(get_db)):
    if payload.username.strip().casefold() == "demo_student":
        raise HTTPException(status_code=409, detail="Reserved user name")
    exists = await db.execute(select(User).where(User.username == payload.username))
    if exists.scalar_one_or_none() is not None:
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="Username already exists")
    user = User(
        username=payload.username,
        password_hash=hash_password(payload.password),
        display_name=payload.display_name or payload.username,
        is_demo=False,
    )
    db.add(user)
    await db.flush()
    db.add(UserAgentSettings(user_id=user.id))
    await db.commit()
    await db.refresh(user)
    refresh_token = get_session_store().issue_refresh_token(str(user.id))
    return TokenResponse(
        access_token=create_access_token(user.id),
        refresh_token=refresh_token,
        user_id=str(user.id),
        username=user.username,
        display_name=user.display_name,
        is_demo=user.is_demo,
    )


@router.post("/login", response_model=TokenResponse)
async def login(payload: AuthCredentials, db: AsyncSession = Depends(get_db)):
    result = await db.execute(select(User).where(User.username == payload.username))
    user = result.scalar_one_or_none()
    if (user is None or user.is_demo or user.username == "demo_student"
            or not verify_password(payload.password, user.password_hash)):
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid credentials")
    refresh_token = get_session_store().issue_refresh_token(str(user.id))
    return TokenResponse(
        access_token=create_access_token(user.id),
        refresh_token=refresh_token,
        user_id=str(user.id),
        username=user.username,
        display_name=user.display_name,
        is_demo=user.is_demo,
    )


@router.post("/refresh", response_model=TokenResponse)
async def refresh(payload: RefreshRequest, db: AsyncSession = Depends(get_db)):
    store = get_session_store()
    try:
        user_id_str, new_refresh_token = store.rotate_refresh_token(payload.refresh_token)
        user_id = UUID(user_id_str)
    except ValueError as exc:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail=str(exc)) from exc
    result = await db.execute(select(User).where(User.id == user_id))
    user = result.scalar_one_or_none()
    if user is None or user.is_demo or user.username == "demo_student":
        store.revoke_refresh_token(new_refresh_token)
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid session user")
    return TokenResponse(
        access_token=create_access_token(user.id),
        refresh_token=new_refresh_token,
        user_id=str(user.id),
        username=user.username,
        display_name=user.display_name,
        is_demo=user.is_demo,
    )


@router.post("/logout")
async def logout(
    payload: Optional[LogoutRequest] = None,
    credentials: Optional[HTTPAuthorizationCredentials] = Depends(bearer_scheme),
) -> dict:
    if credentials is None or credentials.scheme.lower() != "bearer":
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Authentication required")
    claims = decode_access_token_claims(credentials.credentials)
    store = get_session_store()
    jti = claims.get("jti")
    exp = claims.get("exp")
    if jti and exp is not None:
        store.revoke_jti(str(jti), float(exp))
    if payload and payload.refresh_token:
        store.revoke_refresh_token(payload.refresh_token)
    return {"status": "logged_out"}


@router.post("/demo-login", status_code=status.HTTP_410_GONE)
async def demo_login():
    # Do not reassign a historical shared account or infer ownership of its index.
    raise HTTPException(status_code=410, detail="Shared demo login retired. Upgrade the client.")


@router.get("/me")
async def get_me(user: User = Depends(get_current_user)) -> dict:
    return {
        "user_id": str(user.id),
        "username": user.username,
        "display_name": user.display_name,
        "is_demo": user.is_demo,
    }
