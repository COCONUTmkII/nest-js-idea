import { Controller, Get, Param } from '@nestjs/common';
import { ParseIntPipe } from './parse.pipe';

@Controller()
export class UsersController {
    @Get(':id')
    find(@Param('id', ParseIntPipe) id: number) {
        return id;
    }
}
