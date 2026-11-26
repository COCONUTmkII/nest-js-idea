import { Injectable } from '@nestjs/common';
import { PassportStrategy } from '@nestjs/passport';
import { Strategy } from 'passport-local';

@Injectable()
export class <warning descr="Provider is not registered in any module">LocalStrategy</warning> extends PassportStrategy(Strategy) {}
