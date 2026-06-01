from sqlalchemy import Boolean, Column, Float, ForeignKey, Integer, String, Text
from sqlalchemy.orm import relationship
from .database import Base

class User(Base):
    __tablename__ = "users"
    id = Column(Integer, primary_key=True, index=True)
    name = Column(String, nullable=False)
    email = Column(String, unique=True, index=True, nullable=False)
    password_hash = Column(String, nullable=False)
    role = Column(String, default="old_person")
    homes = relationship("CareHome", back_populates="owner")

class CareHome(Base):
    __tablename__ = "care_homes"
    id = Column(Integer, primary_key=True, index=True)
    owner_id = Column(Integer, ForeignKey("users.id"), nullable=False)
    name = Column(String, nullable=False)
    city = Column(String, nullable=False)
    address = Column(String, nullable=False)
    description = Column(Text, nullable=False)
    price_per_month = Column(Float, nullable=False)
    contact_name = Column(String, nullable=False, default="")
    contact_phone = Column(String, nullable=False, default="")
    availability_status = Column(String, nullable=False, default="Available")
    rooms_available = Column(Integer, nullable=False, default=0)
    total_rooms = Column(Integer, nullable=False, default=0)
    care_type = Column(String, nullable=False, default="Residential Care")
    rating = Column(Float, nullable=False, default=4.5)
    is_approved = Column(Boolean, default=False)
    is_rejected = Column(Boolean, default=False)
    owner = relationship("User", back_populates="homes")


class Enquiry(Base):
    __tablename__ = "enquiries"
    id = Column(Integer, primary_key=True, index=True)
    user_id = Column(Integer, ForeignKey("users.id"), nullable=False)
    home_id = Column(Integer, ForeignKey("care_homes.id"), nullable=False)
    message = Column(Text, nullable=False)


class Booking(Base):
    __tablename__ = "bookings"
    id = Column(Integer, primary_key=True, index=True)
    user_id = Column(Integer, ForeignKey("users.id"), nullable=False)
    home_id = Column(Integer, ForeignKey("care_homes.id"), nullable=False)
    notes = Column(Text, nullable=False, default="")
    status = Column(String, nullable=False, default="requested")
