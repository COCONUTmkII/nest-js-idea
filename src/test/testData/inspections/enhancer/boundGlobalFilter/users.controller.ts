import { Controller, UseFilters } from '@nestjs/common';
import { HttpExceptionFilter } from './http.filter';

@Controller()
@UseFilters(HttpExceptionFilter)
export class UsersController {}
