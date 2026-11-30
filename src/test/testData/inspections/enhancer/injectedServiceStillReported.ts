import { Controller, Injectable } from '@nestjs/common';

@Injectable()
export class <warning descr="Provider is not registered in any module">UsersService</warning> {}

@Controller()
export class UsersController {
    constructor(private readonly users: UsersService) {}
}
