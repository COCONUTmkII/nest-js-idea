import { Controller, UseGuards } from '@nestjs/common';
import { JwtAuthGuard } from './jwt.guard';

@Controller()
@UseGuards(JwtAuthGuard)
export class UsersController {}
