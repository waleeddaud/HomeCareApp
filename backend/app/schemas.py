from pydantic import BaseModel, EmailStr
from typing import Optional

class SignupRequest(BaseModel):
    name: str
    email: EmailStr
    password: str
    role: str

class LoginRequest(BaseModel):
    email: EmailStr
    password: str

class AuthResponse(BaseModel):
    token: str
    user_id: int
    role: str

class HomeCreate(BaseModel):
    name: str
    city: str
    address: str
    description: str
    price_per_month: float

class HomeResponse(BaseModel):
    id: int
    owner_id: int
    name: str
    city: str
    address: str
    description: str
    price_per_month: float
    is_approved: bool

    class Config:
        from_attributes = True

class HomeApprove(BaseModel):
    is_approved: bool

class SearchQuery(BaseModel):
    city: Optional[str] = None
    min_price: Optional[float] = None
    max_price: Optional[float] = None


class EnquiryCreate(BaseModel):
    home_id: int
    message: str

class EnquiryResponse(BaseModel):
    id: int
    user_id: int
    home_id: int
    message: str

    class Config:
        from_attributes = True
