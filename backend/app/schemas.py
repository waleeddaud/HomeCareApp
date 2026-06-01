from pydantic import BaseModel
from typing import Optional

class SignupRequest(BaseModel):
    name: str
    email: str
    password: str
    role: str

class LoginRequest(BaseModel):
    email: str
    password: str

class AuthResponse(BaseModel):
    token: str
    user_id: int
    role: str

class UserResponse(BaseModel):
    id: int
    name: str
    email: str
    role: str

    class Config:
        from_attributes = True

class HomeCreate(BaseModel):
    name: str
    city: str
    address: str
    description: str
    price_per_month: float
    contact_name: str
    contact_phone: str
    availability_status: str = "Available"
    rooms_available: int = 0
    total_rooms: int = 0
    care_type: str = "Residential Care"
    rating: float = 4.5

class HomeResponse(BaseModel):
    id: int
    owner_id: int
    name: str
    city: str
    address: str
    description: str
    price_per_month: float
    contact_name: str
    contact_phone: str
    availability_status: str
    rooms_available: int
    total_rooms: int
    care_type: str
    rating: float
    is_approved: bool
    is_rejected: bool = False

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


class BookingCreate(BaseModel):
    home_id: int
    notes: str = ""

class BookingResponse(BaseModel):
    id: int
    user_id: int
    home_id: int
    notes: str
    status: str

    class Config:
        from_attributes = True
