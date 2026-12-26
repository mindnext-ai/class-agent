from __future__ import annotations

from pydantic import BaseModel, Field
from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.database import get_db
from app.core.security import (
    create_access_token,
    get_current_user,
    hash_password,
    verify_password,
)
from app.models.entities import User, UserAgentSettings

router = APIRouter(prefix="/auth", tags=["auth"])


class AuthCredentials(BaseModel):
    username: str = Field(min_length=3, max_length=128)
    password: str = Field(min_length=6, max_length=128)
    display_name: str = Field(default="", max_length=128)


class TokenResponse(BaseModel):
    access_token: str
    token_type: str = "bearer"
    user_id: str
    username: str
    display_name: str
    is_demo: bool


@router.post("/register", response_model=TokenResponse, status_code=status.HTTP_201_CREATED)
async def register(payload: AuthCredentials, db: AsyncSession = Depends(get_db)):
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
    return TokenResponse(
        access_token=create_access_token(user.id),
        user_id=str(user.id),
        username=user.username,
        display_name=user.display_name,
        is_demo=user.is_demo,
    )


@router.post("/login", response_model=TokenResponse)
async def login(payload: AuthCredentials, db: AsyncSession = Depends(get_db)):
    result = await db.execute(select(User).where(User.username == payload.username))
    user = result.scalar_one_or_none()
    if user is None or not verify_password(payload.password, user.password_hash):
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid credentials")
    return TokenResponse(
        access_token=create_access_token(user.id),
        user_id=str(user.id),
        username=user.username,
        display_name=user.display_name,
        is_demo=user.is_demo,
    )


@router.post("/demo-login", response_model=TokenResponse)
async def demo_login(db: AsyncSession = Depends(get_db)):
    demo_username = "demo_student"
    result = await db.execute(select(User).where(User.username == demo_username))
    user = result.scalar_one_or_none()
    if user is None:
        user = User(
            username=demo_username,
            password_hash=hash_password("demo_only_not_for_prod"),
            display_name="演示账号",
            is_demo=True,
        )
        db.add(user)
        await db.flush()
        db.add(UserAgentSettings(user_id=user.id))
        await db.commit()
        await db.refresh(user)
    return TokenResponse(
        access_token=create_access_token(user.id),
        user_id=str(user.id),
        username=user.username,
        display_name=user.display_name,
        is_demo=user.is_demo,
    )


@router.get("/me")
async def get_me(user: User = Depends(get_current_user)) -> dict:
    return {
        "user_id": str(user.id),
        "username": user.username,
        "display_name": user.display_name,
        "is_demo": user.is_demo,
    }
